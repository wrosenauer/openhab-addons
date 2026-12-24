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

import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The {@link VehicleOperation} dto names a remote operation the vehicle supports. The name matches
 * the {@code operationId} of the corresponding API endpoint, e.g. {@code startCharging}.
 * <p>
 * Since API 1.2.0 it also lists the request body fields of the operation that depend on the vehicle
 * and that the vehicle supports. The list is null if the API did not report it (before 1.2.0).
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class VehicleOperation {

    public String name = "";
    public @Nullable List<VehicleDependentParameter> vehicleDependentParameters;
    // reported since API 1.3.0
    public @Nullable Boolean requiresSpin;
}
