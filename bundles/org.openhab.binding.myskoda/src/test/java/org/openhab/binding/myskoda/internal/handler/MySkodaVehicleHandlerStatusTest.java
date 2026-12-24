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

import static org.mockito.Mockito.verify;
import static org.openhab.binding.myskoda.internal.MySkodaBindingConstants.*;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openhab.binding.myskoda.internal.MySkodaStateDescriptionProvider;
import org.openhab.binding.myskoda.internal.api.dto.OverallVehicleStatus;
import org.openhab.binding.myskoda.internal.api.dto.VehicleStatus;
import org.openhab.binding.myskoda.internal.api.dto.VehicleStatusDetail;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.OpenClosedType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;

/**
 * Tests the states of the status group's channels.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@ExtendWith(MockitoExtension.class)
@NonNullByDefault
class MySkodaVehicleHandlerStatusTest {

    private static final ThingUID THING_UID = new ThingUID(THING_TYPE_VEHICLE, "home", "mycar");

    private @Mock @NonNullByDefault({}) ThingHandlerCallback callback;
    private @Mock @NonNullByDefault({}) MySkodaStateDescriptionProvider stateDescriptionProvider;

    private @NonNullByDefault({}) MySkodaVehicleHandler handler;

    @BeforeEach
    void setUp() {
        handler = new MySkodaVehicleHandler(ThingBuilder.create(THING_TYPE_VEHICLE, THING_UID).build(),
                stateDescriptionProvider);
        handler.setCallback(callback);
    }

    @Test
    void mapsKnownValues() {
        handler.updateStatusGroup(status("YES", "OPEN", "CLOSED", "ON", "OPEN", "CLOSED", "OPEN"));

        verifyState(CHANNEL_LOCKED, OnOffType.ON);
        verifyState(CHANNEL_DOORS, OpenClosedType.OPEN);
        verifyState(CHANNEL_WINDOWS, OpenClosedType.CLOSED);
        verifyState(CHANNEL_LIGHTS, OnOffType.ON);
        verifyState(CHANNEL_SUNROOF, OpenClosedType.OPEN);
        verifyState(CHANNEL_TRUNK, OpenClosedType.CLOSED);
        verifyState(CHANNEL_BONNET, OpenClosedType.OPEN);
    }

    @Test
    void mapsOtherValuesToUndef() {
        handler.updateStatusGroup(status("UNKNOWN", "UNKNOWN", "UNSUPPORTED", "UNKNOWN", "UNSUPPORTED", "", "AJAR"));

        verifyState(CHANNEL_LOCKED, UnDefType.UNDEF);
        verifyState(CHANNEL_DOORS, UnDefType.UNDEF);
        verifyState(CHANNEL_WINDOWS, UnDefType.UNDEF);
        verifyState(CHANNEL_LIGHTS, UnDefType.UNDEF);
        verifyState(CHANNEL_SUNROOF, UnDefType.UNDEF);
        verifyState(CHANNEL_TRUNK, UnDefType.UNDEF);
        verifyState(CHANNEL_BONNET, UnDefType.UNDEF);
    }

    @Test
    void passesOnTheValuesOfStringChannels() {
        VehicleStatus status = status("NO", "OPEN", "CLOSED", "OFF", "CLOSED", "CLOSED", "CLOSED");
        OverallVehicleStatus overall = new OverallVehicleStatus();
        overall.doorsLocked = "TRUNK_OPENED";
        overall.reliableLockStatus = "UNLOCKED";
        status.overall = overall;

        handler.updateStatusGroup(status);

        verifyState(CHANNEL_OVERALL_DOORS_LOCKED, new StringType("TRUNK_OPENED"));
        verifyState(CHANNEL_RELIABLE_LOCK_STATUS, new StringType("UNLOCKED"));
    }

    private void verifyState(String channelId, State state) {
        verify(callback).stateUpdated(new ChannelUID(THING_UID, GROUP_STATUS, channelId), state);
    }

    private static VehicleStatus status(String locked, String doors, String windows, String lights, String sunroof,
            String trunk, String bonnet) {
        OverallVehicleStatus overall = new OverallVehicleStatus();
        overall.locked = locked;
        overall.doors = doors;
        overall.windows = windows;
        overall.lights = lights;
        VehicleStatusDetail detail = new VehicleStatusDetail();
        detail.sunroof = sunroof;
        detail.trunk = trunk;
        detail.bonnet = bonnet;
        VehicleStatus status = new VehicleStatus();
        status.overall = overall;
        status.detail = detail;
        return status;
    }
}
