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
package org.openhab.binding.myskoda.internal.api.dto;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.binding.myskoda.internal.api.MySkodaGson;

import com.google.gson.Gson;

/**
 * Tests that a {@link VehicleResponse} as returned by {@code GET /api/v1/vehicles/{vin}} is
 * correctly deserialized from JSON matching the MySkoda public API's OpenAPI schema.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
class VehicleResponseDeserializationTest {

    private final Gson gson = MySkodaGson.get();

    @Test
    void deserializesBevVehicleResponse() throws IOException {
        VehicleResponse response = gson.fromJson(readFixture("vehicle-bev.json"), VehicleResponse.class);

        assertThat(response, notNullValue());
        Vehicle vehicle = response.vehicle;
        assertThat(vehicle, notNullValue());
        assertThat(vehicle.vin, is("TMBJB9NY5RF999999"));
        assertThat(vehicle.name, is("My Enyaq"));

        assertThat(vehicle.status, notNullValue());
        OverallVehicleStatus overall = vehicle.status.overall;
        assertThat(overall, notNullValue());
        assertThat(overall.doorsLocked, is("YES"));
        assertThat(overall.locked, is("YES"));

        assertThat(vehicle.odometer, notNullValue());
        assertThat(vehicle.odometer.mileageInKm, is(12753L));

        assertThat(vehicle.parkingPosition, notNullValue());
        assertThat(vehicle.parkingPosition.gpsCoordinates, notNullValue());
        assertThat(vehicle.parkingPosition.gpsCoordinates.latitude, is(37.4224428));

        assertThat(vehicle.charging, notNullValue());
        assertThat(vehicle.charging.status, notNullValue());
        assertThat(vehicle.charging.status.state, is("CHARGING"));
        assertThat(vehicle.charging.status.plugConnectionState, is("CONNECTED"));
        assertThat(vehicle.charging.status.plugLockState, is("LOCKED"));
        assertThat(vehicle.charging.status.battery, notNullValue());
        assertThat(vehicle.charging.status.battery.stateOfChargeInPercent, is(71));
        assertThat(vehicle.charging.settings, notNullValue());
        assertThat(vehicle.charging.settings.targetStateOfChargeInPercent, is(80));
        assertThat(vehicle.charging.settings.availableChargeModes, is(List.of("MANUAL", "TIMER")));

        assertThat(vehicle.operations, notNullValue());
        assertThat(vehicle.operations.size(), is(7));
        assertThat(vehicle.operations.get(0).name, is("startCharging"));
        assertThat(vehicle.operations.get(0).vehicleDependentParameters, is(List.of()));
        assertThat(vehicle.operations.get(0).requiresSpin, is(false));
        assertThat(vehicle.operations.get(2).name, is("setChargingCurrent"));
        assertThat(vehicle.operations.get(2).vehicleDependentParameters.get(0).name, is("maxChargingCurrentAmpere"));

        assertThat(vehicle.chargingProfiles, notNullValue());
        assertThat(vehicle.chargingProfiles.profiles.size(), is(2));
        assertThat(vehicle.chargingProfiles.currentVehiclePositionProfile, notNullValue());
        assertThat(vehicle.chargingProfiles.currentVehiclePositionProfile.id, is(123456L));
        assertThat(vehicle.chargingProfiles.currentVehiclePositionProfile.nextChargingTime, is("22:00"));

        assertThat(vehicle.airConditioning, notNullValue());
        assertThat(vehicle.airConditioning.state, is("HEATING"));
        assertThat(vehicle.airConditioning.targetTemperature, notNullValue());
        assertThat(vehicle.airConditioning.targetTemperature.value, is(22.5));
        assertThat(vehicle.airConditioning.windowHeating, notNullValue());
        assertThat(vehicle.airConditioning.windowHeating.front, is("ON"));

        // a BEV does not report fuelStatus - only an UNSUPPORTED error for it
        assertThat(vehicle.fuelStatus, is((FuelStatus) null));
        assertThat(response.errors, notNullValue());
        assertThat(response.errors.size(), is(1));
        assertThat(response.errors.get(0).type, is("FUEL_STATUS_UNSUPPORTED"));
    }

    @Test
    void deserializesApi120Additions() {
        VehicleResponse response = gson.fromJson("""
                {"vehicle": {"vin": "TMBJB9NY5RF999999",
                  "charging": {"status": {"state": "CHARGING_ERROR", "chargingErrorReason": "NO_GRID_VOLTAGE"}},
                  "operations": [
                    {"name": "startAuxiliaryHeating", "vehicleDependentParameters": [{"name": "startMode"}]},
                    {"name": "stopAuxiliaryHeating"}
                  ]}}
                """, VehicleResponse.class);

        Vehicle vehicle = response.vehicle;
        assertThat(vehicle, notNullValue());
        assertThat(vehicle.charging.status.state, is("CHARGING_ERROR"));
        assertThat(vehicle.charging.status.chargingErrorReason, is("NO_GRID_VOLTAGE"));
        assertThat(vehicle.operations.get(0).vehicleDependentParameters.get(0).name, is("startMode"));
        // not reported before API 1.2.0
        assertThat(vehicle.operations.get(1).vehicleDependentParameters, is((List<VehicleDependentParameter>) null));
    }

    @Test
    void explicitNullsKeepTheDefaults() {
        VehicleResponse response = gson.fromJson("""
                {"vehicle": {"vin": "TMBJB9NY5RF999999", "name": null,
                  "status": {"overall": {"locked": "YES", "doorsLocked": null}},
                  "odometer": {"carCapturedTimestamp": "2026-06-01T12:00:00Z"},
                  "charging": {"status": {"state": null, "chargingErrorReason": null}},
                  "chargingProfiles": {"profiles": null},
                  "operations": null},
                 "errors": null}
                """, VehicleResponse.class);

        Vehicle vehicle = response.vehicle;
        assertThat(vehicle, notNullValue());
        assertThat(vehicle.name, is(""));
        assertThat(vehicle.status.overall.doorsLocked, is(""));
        assertThat(vehicle.charging.status.state, is(""));
        assertThat(vehicle.charging.status.chargingErrorReason, is(""));
        assertThat(vehicle.chargingProfiles.profiles, is(List.of()));
        assertThat(response.errors, is(List.of()));
        // fields without a default stay null: unknown operations are not "no operations"
        assertThat(vehicle.operations, is((List<VehicleOperation>) null));
        assertThat(vehicle.odometer.mileageInKm, is((Long) null));
    }

    private String readFixture(String name) throws IOException {
        try (InputStream inputStream = VehicleResponseDeserializationTest.class.getResourceAsStream(name)) {
            if (inputStream == null) {
                throw new IOException("Fixture not found: " + name);
            }
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
