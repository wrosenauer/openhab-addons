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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.openhab.binding.myskoda.internal.MySkodaBindingConstants.THING_TYPE_ACCOUNT;

import java.util.Map;
import java.util.Objects;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jetty.client.HttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openhab.binding.myskoda.internal.api.MySkodaApiClient;
import org.openhab.binding.myskoda.internal.api.exception.MySkodaAuthException;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.BridgeBuilder;

/**
 * Tests the status handling of the {@link MySkodaAccountHandler}.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
class MySkodaAccountHandlerTest {

    private final ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
    private @NonNullByDefault({}) Bridge bridge;
    private @NonNullByDefault({}) MySkodaAccountHandler handler;

    @BeforeEach
    void setUp() {
        bridge = BridgeBuilder.create(THING_TYPE_ACCOUNT, new ThingUID(THING_TYPE_ACCOUNT, "home"))
                .withConfiguration(new Configuration(Map.of("apiKey", "key"))).build();
        handler = new MySkodaAccountHandler(bridge, mock(HttpClient.class));
        handler.setCallback(callback);
    }

    @Test
    void anyRejectedKeyTakesTheBridgeOffline() {
        handler.initialize();

        handler.reportAuthError(new MySkodaAuthException("invalid key", true, false));

        verify(callback).statusUpdated(eq(bridge), argThat(status -> status.getStatus() == ThingStatus.OFFLINE
                && status.getStatusDetail() == ThingStatusDetail.CONFIGURATION_ERROR));
    }

    @Test
    void aKeyThatDoesNotCoverOneVehicleKeepsTheBridgeOnline() {
        handler.initialize();
        bridge.setStatusInfo(new ThingStatusInfo(ThingStatus.ONLINE, ThingStatusDetail.NONE, null));

        handler.reportAuthError(new MySkodaAuthException("not authorized", false, false));

        verify(callback, never()).statusUpdated(any(), argThat(status -> status.getStatus() == ThingStatus.OFFLINE));
    }

    @Test
    void aSuccessfulCallBringsTheBridgeBackOnline() {
        handler.initialize();
        bridge.setStatusInfo(
                new ThingStatusInfo(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR, "rejected"));

        handler.reportSuccess();

        verify(callback, times(2)).statusUpdated(eq(bridge),
                argThat(status -> status.getStatus() == ThingStatus.ONLINE));
    }

    @Test
    void reinitializationKeepsTheClientAndItsRateLimits() {
        handler.initialize();
        MySkodaApiClient client = Objects.requireNonNull(handler.getApiClient());

        handler.dispose();
        assertThat(handler.getApiClient(), is(nullValue()));

        handler.initialize();
        assertThat(handler.getApiClient(), is(sameInstance(client)));
    }
}
