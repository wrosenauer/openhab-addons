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
package org.openhab.binding.myskoda.internal.api.exception;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * The {@link MySkodaAuthException} is thrown when the API key is missing, expired
 * (HTTP 401 {@code api-key-expired}) or not authorized for the requested vehicle
 * (HTTP 403 {@code api-key-not-authorized} / {@code operation-not-authorized}).
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public class MySkodaAuthException extends MySkodaApiException {

    private static final long serialVersionUID = 1L;

    private final boolean keyRejected;
    private final boolean expired;

    /**
     * @param keyRejected true if the API rejected the key itself (HTTP 401), false if the key is
     *            valid but does not cover the vehicle (HTTP 403)
     * @param expired true if the key was rejected because it expired
     */
    public MySkodaAuthException(String message, boolean keyRejected, boolean expired) {
        super(message);
        this.keyRejected = keyRejected;
        this.expired = expired;
    }

    /**
     * @return true if the API rejected the key itself (HTTP 401): it is expired, revoked or invalid
     */
    public boolean isKeyRejected() {
        return keyRejected;
    }

    /**
     * @return true if the key was rejected because it expired (HTTP 401 with the problem type
     *         {@code api-key-expired})
     */
    public boolean isExpired() {
        return expired;
    }
}
