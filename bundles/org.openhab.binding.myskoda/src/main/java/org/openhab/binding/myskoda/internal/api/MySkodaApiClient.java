/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.myskoda.internal.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.Request;
import org.eclipse.jetty.client.StringRequestContent;
import org.eclipse.jetty.client.WWWAuthenticationProtocolHandler;
import org.eclipse.jetty.http.HttpMethod;
import org.openhab.binding.myskoda.internal.api.dto.ChargeMode;
import org.openhab.binding.myskoda.internal.api.dto.ChargingCurrent;
import org.openhab.binding.myskoda.internal.api.dto.ChargingLimit;
import org.openhab.binding.myskoda.internal.api.dto.ProblemDetail;
import org.openhab.binding.myskoda.internal.api.dto.StartAirConditioningConfiguration;
import org.openhab.binding.myskoda.internal.api.dto.StartAuxiliaryHeatingConfiguration;
import org.openhab.binding.myskoda.internal.api.dto.TargetTemperature;
import org.openhab.binding.myskoda.internal.api.dto.VehicleResponse;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaApiException;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaAuthException;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaRateLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

/**
 * The {@link MySkodaApiClient} talks to the MySkoda public API
 * ({@code https://public.api.connect.skoda-auto.cz}), authenticating with the
 * {@code X-API-Key} header. One instance is owned by the account bridge and shared by all
 * vehicle things below it; it keeps one {@link MySkodaRateLimiter} per VIN.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class MySkodaApiClient {

    static final String BASE_URL = "https://public.api.connect.skoda-auto.cz";
    private static final int REQUEST_TIMEOUT_MS = 10_000;

    private static final String PROBLEM_API_KEY_EXPIRED = "/api-key-expired";
    private static final String PROBLEM_OPERATION_NOT_AUTHORIZED = "/operation-not-authorized";
    private static final String PROBLEM_VEHICLE_NOT_ACCEPTING_REQUESTS = "/vehicle-not-accepting-requests";

    private final Logger logger = LoggerFactory.getLogger(MySkodaApiClient.class);
    private final HttpClient httpClient;
    private final Map<String, MySkodaRateLimiter> rateLimiters = new ConcurrentHashMap<>();
    private final Gson gson = MySkodaGson.get();

    private final String baseUrl;
    private volatile String apiKey;
    private volatile @Nullable String apiKeyExpiresAt;

    /**
     * @param httpClient a client prepared with {@link #prepareHttpClient(HttpClient)}
     */
    public MySkodaApiClient(HttpClient httpClient, String apiKey) {
        this(httpClient, apiKey, BASE_URL);
    }

    MySkodaApiClient(HttpClient httpClient, String apiKey, String baseUrl) {
        this.httpClient = httpClient;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
    }

    /**
     * Prepare a started, dedicated {@link HttpClient} for the API. The API answers a rejected API
     * key with a {@code 401} that carries no {@code WWW-Authenticate} header - there is no challenge
     * for API-key authentication. Jetty's authentication protocol handler rejects such a response
     * as a protocol violation before it can be read, hiding the actual problem (e.g. an expired
     * key), so the handler is removed. This must not be done on openHAB's shared common client.
     */
    public static void prepareHttpClient(HttpClient httpClient) {
        httpClient.getProtocolHandlers().remove(WWWAuthenticationProtocolHandler.NAME);
    }

    /**
     * Use another API key. The per-vehicle rate limits are kept, since the quota belongs to the
     * vehicle, not to the key.
     */
    public void setApiKey(String apiKey) {
        if (!apiKey.equals(this.apiKey)) {
            this.apiKey = apiKey;
            apiKeyExpiresAt = null;
        }
    }

    /**
     * @return the value of the last seen {@code X-API-Key-Expires-At} response header, or null if
     *         no call has succeeded yet.
     */
    public @Nullable String getApiKeyExpiresAt() {
        return apiKeyExpiresAt;
    }

    /**
     * @param include the parts of the vehicle data to return (e.g. {@code chargingProfiles}); all parts
     *            the vehicle supports when empty
     */
    public VehicleResponse getVehicle(String vin, String... include)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        ContentResponse response = execute(HttpMethod.GET, vin,
                include.length == 0 ? "" : "?include=" + String.join(",", include), null);
        try {
            VehicleResponse vehicleResponse = gson.fromJson(response.getContentAsString(), VehicleResponse.class);
            return vehicleResponse == null ? new VehicleResponse() : vehicleResponse;
        } catch (JsonParseException e) {
            throw new MySkodaApiException("Could not parse vehicle response", e);
        }
    }

    public void startCharging(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/charging/start", null);
    }

    public void stopCharging(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/charging/stop", null);
    }

    public void setChargingLimit(String vin, int targetStateOfChargeInPercent)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.PUT, vin, "/charging/limit", gson.toJson(new ChargingLimit(targetStateOfChargeInPercent)));
    }

    public void setChargeMode(String vin, String chargeMode)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.PUT, vin, "/charging/mode", gson.toJson(new ChargeMode(chargeMode)));
    }

    /**
     * Set the charging current to {@code REDUCED} or {@code MAXIMUM}. Only accepted by vehicles that list
     * {@code chargingCurrent} in the {@code vehicleDependentParameters} of the operation.
     */
    public void setChargingCurrent(String vin, String chargingCurrent)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        ChargingCurrent body = new ChargingCurrent();
        body.chargingCurrent = chargingCurrent;
        execute(HttpMethod.PUT, vin, "/charging/current", gson.toJson(body));
    }

    /**
     * Set the charging current limit in ampere. Only accepted by vehicles that list
     * {@code maxChargingCurrentAmpere} in the {@code vehicleDependentParameters} of the operation.
     */
    public void setMaxChargingCurrent(String vin, int ampere)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        ChargingCurrent body = new ChargingCurrent();
        body.maxChargingCurrentAmpere = ampere;
        execute(HttpMethod.PUT, vin, "/charging/current", gson.toJson(body));
    }

    /**
     * Replace a charging profile. The vehicle applies the submitted profile as a whole, so
     * {@code profile} must be complete, not just the changed fields.
     */
    public void updateChargingProfile(String vin, long profileId, JsonObject profile)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.PUT, vin, "/charging-profiles/" + profileId, profile.toString());
    }

    public void startAirConditioning(String vin, @Nullable TargetTemperature targetTemperature,
            boolean airConditioningWithoutExternalPower)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        StartAirConditioningConfiguration body = new StartAirConditioningConfiguration(targetTemperature,
                airConditioningWithoutExternalPower);
        execute(HttpMethod.POST, vin, "/air-conditioning/start", gson.toJson(body));
    }

    public void stopAirConditioning(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/air-conditioning/stop", null);
    }

    /**
     * Start the auxiliary heating. {@code startMode} and {@code targetTemperature} are left out of the
     * request when null; since API 1.2.0 they must only be sent to vehicles that list them in the
     * {@code vehicleDependentParameters} of the operation. {@code spin} may only be null when the
     * operation does not require it.
     */
    public void startAuxiliaryHeating(String vin, @Nullable String spin, int durationInSeconds,
            @Nullable String startMode, @Nullable TargetTemperature targetTemperature)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        StartAuxiliaryHeatingConfiguration body = new StartAuxiliaryHeatingConfiguration(spin, durationInSeconds);
        body.startMode = startMode;
        body.targetTemperature = targetTemperature;
        execute(HttpMethod.POST, vin, "/auxiliary-heating/start", gson.toJson(body));
    }

    public void stopAuxiliaryHeating(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/auxiliary-heating/stop", null);
    }

    public void startActiveVentilation(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/active-ventilation/start", null);
    }

    public void stopActiveVentilation(String vin)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        execute(HttpMethod.POST, vin, "/active-ventilation/stop", null);
    }

    /**
     * Execute a request against {@code /api/v1/vehicles/{vin}{subPath}}. The quota is tracked per VIN, as
     * the API documentation states that requests are rate-limited per VIN.
     */
    private ContentResponse execute(HttpMethod method, String vin, String subPath, @Nullable String jsonBody)
            throws MySkodaApiException, MySkodaAuthException, MySkodaRateLimitException, InterruptedException {
        String path = "/api/v1/vehicles/" + vin + subPath;
        MySkodaRateLimiter rateLimiter = rateLimiters.computeIfAbsent(vin, v -> new MySkodaRateLimiter());
        rateLimiter.checkAllowed();

        Request request = httpClient.newRequest(baseUrl + path).method(method)
                .timeout(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .headers(headers -> headers.put("X-API-Key", apiKey).put("Accept", "application/json"));
        if (jsonBody != null) {
            request = request.body(new StringRequestContent("application/json", jsonBody));
        }

        ContentResponse response;
        try {
            response = request.send();
        } catch (TimeoutException | ExecutionException e) {
            throw new MySkodaApiException("MySkoda API request failed: " + e.getMessage(), e);
        }

        String expiresAt = response.getHeaders().get("X-API-Key-Expires-At");
        if (expiresAt != null) {
            apiKeyExpiresAt = expiresAt;
        }

        int status = response.getStatus();
        if (status == 200 || status == 202 || status == 204) {
            rateLimiter.onResponse(response.getHeaders());
            return response;
        }
        ProblemDetail problem = parseProblem(response);
        String message = problem.toMessage("HTTP " + status + " " + response.getReason());
        // 401 and 403 responses do not consume quota, but every other error response does and carries
        // the RateLimit-* headers as well
        if (status == 401 || (status == 403 && !problem.type.endsWith(PROBLEM_OPERATION_NOT_AUTHORIZED))) {
            throw new MySkodaAuthException(message, status == 401, problem.type.endsWith(PROBLEM_API_KEY_EXPIRED));
        }
        if (status == 429 && !problem.type.endsWith(PROBLEM_VEHICLE_NOT_ACCEPTING_REQUESTS)) {
            throw new MySkodaRateLimitException(message, rateLimiter.onRateLimited(response.getHeaders()));
        }
        rateLimiter.onResponse(response.getHeaders());
        // the vehicle refusing a single operation (operation-not-authorized, operation-not-supported,
        // operation-disabled, vehicle-not-accepting-requests) is not an API key or quota problem
        logger.debug("MySkoda API request {} {} failed: {}", method, path, message);
        throw new MySkodaApiException(message);
    }

    private ProblemDetail parseProblem(ContentResponse response) {
        try {
            ProblemDetail problem = gson.fromJson(response.getContentAsString(), ProblemDetail.class);
            return problem == null ? new ProblemDetail() : problem;
        } catch (JsonParseException e) {
            return new ProblemDetail();
        }
    }
}
