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

/**
 * The {@link VehicleDependentParameter} dto names a request body field of an operation whose
 * support depends on the vehicle, e.g. {@code startMode} of {@code startAuxiliaryHeating}
 * (API 1.2.0).
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class VehicleDependentParameter {

    public String name = "";
}
