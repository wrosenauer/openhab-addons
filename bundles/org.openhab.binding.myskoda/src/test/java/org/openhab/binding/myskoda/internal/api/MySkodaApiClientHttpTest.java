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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jetty.client.HttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaApiException;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaAuthException;

import com.sun.net.httpserver.HttpServer;

/**
 * Tests {@link MySkodaApiClient} with a real Jetty {@link HttpClient} against a local server that
 * answers like the API does for a rejected key: {@code 401} with a problem body, but without a
 * {@code WWW-Authenticate} header, and checks what is sent over the wire.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
class MySkodaApiClientHttpTest {

    private static final String EXPIRED = "{\"type\":\"https://public.api.connect.skoda-auto.cz/problems/api-key-expired\","
            + "\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"The API key expired on 2026-09-01T00:00:00Z.\"}";

    private @NonNullByDefault({}) HttpServer server;
    private @NonNullByDefault({}) HttpClient httpClient;
    private @NonNullByDefault({}) String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = EXPIRED.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/problem+json");
            exchange.sendResponseHeaders(401, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        httpClient = new HttpClient();
        httpClient.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        httpClient.stop();
        server.stop(0);
    }

    @Test
    void reportsExpiredKeyFromUnauthorizedWithoutChallenge() throws IOException {
        MySkodaApiClient.prepareHttpClient(httpClient);
        MySkodaApiClient client = new MySkodaApiClient(httpClient, "key", baseUrl);

        MySkodaAuthException exception = assertThrows(MySkodaAuthException.class,
                () -> client.getVehicle("TMBJB9NY5RF999999"));

        assertThat(exception.isExpired(), is(true));
        assertThat(exception.getMessage(), containsString("expired"));
    }

    @Test
    void sendsKeyAndJsonBody() throws Exception {
        Map<String, List<String>> received = new ConcurrentHashMap<>();
        server.createContext("/api/", exchange -> {
            for (String name : List.of("X-API-Key", "Accept", "Content-Type")) {
                received.put(name, exchange.getRequestHeaders().getOrDefault(name, List.of()));
            }
            received.put("request", List.of(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
        });
        MySkodaApiClient client = new MySkodaApiClient(httpClient, "key", baseUrl);

        client.setChargingLimit("TMBJB9NY5RF999999", 80);

        assertThat(received.get("X-API-Key"), is(List.of("key")));
        assertThat(received.get("Accept"), is(List.of("application/json")));
        assertThat(received.get("Content-Type"), is(List.of("application/json")));
        assertThat(received.get("request"), is(List.of("PUT", "/api/v1/vehicles/TMBJB9NY5RF999999/charging/limit",
                "{\"targetStateOfChargeInPercent\":80}")));
    }

    @Test
    void unpreparedClientHidesTheUnauthorizedResponse() {
        // documents why prepareHttpClient is needed: Jetty's default handling
        MySkodaApiClient client = new MySkodaApiClient(httpClient, "key", baseUrl);

        MySkodaApiException exception = assertThrows(MySkodaApiException.class,
                () -> client.getVehicle("TMBJB9NY5RF999999"));

        assertThat(exception instanceof MySkodaAuthException, is(false));
        assertThat(exception.getMessage(), containsString("WWW-Authenticate"));
    }
}
