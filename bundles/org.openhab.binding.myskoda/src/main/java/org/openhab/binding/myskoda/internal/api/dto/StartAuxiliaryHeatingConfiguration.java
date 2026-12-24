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

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The {@link StartAuxiliaryHeatingConfiguration} dto is the request body of
 * {@code POST /auxiliary-heating/start}. The vehicle's security PIN ({@code spin}) is
 * required while the operation reports {@code requiresSpin}.
 * {@code targetTemperature} and {@code startMode} may only be sent when the vehicle lists them as
 * vehicle-dependent parameters of the operation; null fields are left out of the request.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class StartAuxiliaryHeatingConfiguration {

    public @Nullable TargetTemperature targetTemperature;
    public @Nullable String spin;
    public int durationInSeconds;
    public @Nullable String startMode;

    public StartAuxiliaryHeatingConfiguration(@Nullable String spin, int durationInSeconds) {
        this.spin = spin;
        this.durationInSeconds = durationInSeconds;
    }
}
