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
package org.openhab.binding.myskoda.internal.config;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * The {@link MySkodaVehicleConfiguration} class contains fields mapping the vehicle thing
 * configuration parameters.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class MySkodaVehicleConfiguration {

    public String vin = "";
    public int refreshInterval = 15;
    public String sPin = "";
    public String chargingProfile = "";
}
