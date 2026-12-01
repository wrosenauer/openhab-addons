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
package org.openhab.binding.myskoda.internal.handler;

import static org.openhab.binding.myskoda.internal.MySkodaBindingConstants.PROPERTY_API_KEY_EXPIRES_AT;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.openhab.binding.myskoda.internal.api.MySkodaApiClient;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaAuthException;
import org.openhab.binding.myskoda.internal.config.MySkodaAccountConfiguration;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseBridgeHandler;
import org.openhab.core.types.Command;

/**
 * The {@link MySkodaAccountHandler} is the Bridge handler for a MySkoda API key. One key can
 * cover several vehicles, so it owns the single {@link MySkodaApiClient} shared by all
 * {@link MySkodaVehicleHandler}s below it. The request quota is tracked per VIN inside the client.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class MySkodaAccountHandler extends BaseBridgeHandler {

    private final HttpClient httpClient;
    // kept when the bridge is re-initialized (e.g. after a configuration change), so the
    // per-vehicle rate limits survive and a running 429 block is honored
    private @Nullable MySkodaApiClient retainedClient;
    // the client while the bridge is initialized with an API key
    private volatile @Nullable MySkodaApiClient apiClient;

    public MySkodaAccountHandler(Bridge bridge, HttpClient httpClient) {
        super(bridge);
        this.httpClient = httpClient;
    }

    @Override
    public void initialize() {
        MySkodaAccountConfiguration config = getConfigAs(MySkodaAccountConfiguration.class);
        if (config.apiKey.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                    "@text/myskoda.account.no-api-key");
            return;
        }
        MySkodaApiClient client = retainedClient;
        if (client == null) {
            client = new MySkodaApiClient(httpClient, config.apiKey);
            retainedClient = client;
        } else {
            client.setApiKey(config.apiKey);
        }
        apiClient = client;
        updateStatus(ThingStatus.ONLINE);
    }

    @Override
    public void dispose() {
        apiClient = null;
        super.dispose();
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        // the account bridge has no channels of its own
    }

    public @Nullable MySkodaApiClient getApiClient() {
        return apiClient;
    }

    /**
     * Called by a {@link MySkodaVehicleHandler} after a successful API call. Surfaces the
     * {@code X-API-Key-Expires-At} value as a bridge property, since the public API has no
     * refresh-token mechanism - the user must regenerate the key in the MySkoda app before it
     * expires - and brings the bridge back online if a rejected key is accepted again.
     */
    public void reportSuccess() {
        MySkodaApiClient client = apiClient;
        if (client == null) {
            return;
        }
        String expiresAt = client.getApiKeyExpiresAt();
        if (expiresAt != null) {
            updateProperty(PROPERTY_API_KEY_EXPIRES_AT, expiresAt);
        }
        if (getThing().getStatus() != ThingStatus.ONLINE) {
            updateStatus(ThingStatus.ONLINE);
        }
    }

    /**
     * Called by a {@link MySkodaVehicleHandler} when the API refused the API key. A key that is
     * rejected (expired, revoked or invalid) takes the bridge offline; a key that only does not
     * cover one vehicle is that vehicle's problem.
     */
    public void reportAuthError(MySkodaAuthException e) {
        if (e.isKeyRejected()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                    e.isExpired() ? "@text/myskoda.account.api-key-expired" : "@text/myskoda.account.api-key-rejected");
        }
    }
}
