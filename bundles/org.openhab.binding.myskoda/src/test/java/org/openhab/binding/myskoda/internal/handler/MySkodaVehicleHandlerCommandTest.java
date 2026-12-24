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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.openhab.binding.myskoda.internal.MySkodaBindingConstants.*;

import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openhab.binding.myskoda.internal.MySkodaStateDescriptionProvider;
import org.openhab.binding.myskoda.internal.api.MySkodaApiClient;
import org.openhab.binding.myskoda.internal.api.dto.Vehicle;
import org.openhab.binding.myskoda.internal.api.dto.VehicleDependentParameter;
import org.openhab.binding.myskoda.internal.api.dto.VehicleOperation;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;

/**
 * Tests which requests {@link MySkodaVehicleHandler} sends for commands whose support or content
 * depends on what the vehicle reports for the operation.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@NonNullByDefault
class MySkodaVehicleHandlerCommandTest {

    private static final ThingUID BRIDGE_UID = new ThingUID(THING_TYPE_ACCOUNT, "home");
    private static final ThingUID THING_UID = new ThingUID(THING_TYPE_VEHICLE, BRIDGE_UID, "mycar");
    private static final ChannelUID CURRENT = new ChannelUID(THING_UID, GROUP_CHARGING, CHANNEL_MAX_CHARGE_CURRENT);
    private static final ChannelUID AMPERE = new ChannelUID(THING_UID, GROUP_CHARGING,
            CHANNEL_MAX_CHARGE_CURRENT_AMPERE);
    private static final ChannelUID AUXILIARY_HEATING = new ChannelUID(THING_UID, GROUP_AUXILIARY_HEATING,
            CHANNEL_AUXILIARY_HEATING);

    private @Mock @NonNullByDefault({}) ThingHandlerCallback callback;
    private @Mock @NonNullByDefault({}) MySkodaStateDescriptionProvider stateDescriptionProvider;
    private @Mock @NonNullByDefault({}) Bridge bridge;
    private @Mock @NonNullByDefault({}) MySkodaAccountHandler accountHandler;
    private @Mock @NonNullByDefault({}) MySkodaApiClient apiClient;

    private @NonNullByDefault({}) MySkodaVehicleHandler handler;

    @BeforeEach
    void setUp() {
        when(callback.getBridge(BRIDGE_UID)).thenReturn(bridge);
        when(bridge.getHandler()).thenReturn(accountHandler);
        when(accountHandler.getApiClient()).thenReturn(apiClient);
        Thing thing = ThingBuilder.create(THING_TYPE_VEHICLE, THING_UID).withBridge(BRIDGE_UID).build();
        handler = new MySkodaVehicleHandler(thing, stateDescriptionProvider);
        handler.setCallback(callback);
    }

    @Test
    void sendsTheLimitInAmpere() throws Exception {
        support(OPERATION_SET_CHARGING_CURRENT, false, PARAMETER_MAX_CHARGING_CURRENT_AMPERE);

        handler.handleCommand(AMPERE, new DecimalType(10));
        handler.handleCommand(AMPERE, new QuantityType<>("13 A"));
        handler.handleCommand(AMPERE, new QuantityType<>("32000 mA"));
        handler.handleCommand(AMPERE, new QuantityType<>("5 kW"));
        handler.handleCommand(CURRENT, new StringType("REDUCED"));

        verify(apiClient).setMaxChargingCurrent("", 10);
        verify(apiClient).setMaxChargingCurrent("", 13);
        verify(apiClient).setMaxChargingCurrent("", 32);
        verify(apiClient, never()).setMaxChargingCurrent("", 5);
        verify(apiClient, never()).setChargingCurrent(anyString(), anyString());
    }

    @Test
    void sendsTheCurrentSetting() throws Exception {
        support(OPERATION_SET_CHARGING_CURRENT, false, PARAMETER_CHARGING_CURRENT);

        handler.handleCommand(CURRENT, new StringType("REDUCED"));
        handler.handleCommand(AMPERE, new DecimalType(10));

        verify(apiClient).setChargingCurrent("", "REDUCED");
        verify(apiClient, never()).setMaxChargingCurrent(anyString(), anyInt());
    }

    @Test
    void doesNotStartAuxiliaryHeatingWithoutARequiredSpin() {
        support(OPERATION_START_AUXILIARY_HEATING, true);
        handler.handleCommand(AUXILIARY_HEATING, OnOffType.ON);

        // before API 1.3.0
        support(OPERATION_START_AUXILIARY_HEATING, null);
        handler.handleCommand(AUXILIARY_HEATING, OnOffType.ON);

        verifyNoInteractions(apiClient);
    }

    @Test
    void startsAuxiliaryHeatingWithoutSpinWhenNotRequired() throws Exception {
        support(OPERATION_START_AUXILIARY_HEATING, false);

        handler.handleCommand(AUXILIARY_HEATING, OnOffType.ON);

        verify(apiClient).startAuxiliaryHeating(eq(""), isNull(), anyInt(), any(), any());
    }

    private void support(String name, @Nullable Boolean requiresSpin, String... parameters) {
        VehicleOperation operation = new VehicleOperation();
        operation.name = name;
        operation.requiresSpin = requiresSpin;
        operation.vehicleDependentParameters = List.of(parameters).stream().map(parameterName -> {
            VehicleDependentParameter parameter = new VehicleDependentParameter();
            parameter.name = parameterName;
            return parameter;
        }).toList();
        Vehicle vehicle = new Vehicle();
        vehicle.operations = List.of(operation);
        handler.updateChannelStructure(vehicle, List.of());
    }
}
