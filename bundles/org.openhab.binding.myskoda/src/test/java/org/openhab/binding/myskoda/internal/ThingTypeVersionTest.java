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
package org.openhab.binding.myskoda.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;

/**
 * Makes sure the {@code thingTypeVersion} of the vehicle thing type matches the highest
 * instruction set in the update instructions. Without it, newly created things start at version 0
 * and get all instructions applied - which fails with "Duplicate channels" for every
 * {@code add-channel} of a channel the new thing already has.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
class ThingTypeVersionTest {

    @Test
    void thingTypeVersionMatchesLatestUpdateInstructions() throws IOException {
        String thingType = read("/OH-INF/thing/vehicle.xml");
        String instructions = read("/OH-INF/update/instructions.xml");

        Matcher version = Pattern.compile("<property name=\"thingTypeVersion\">(\\d+)</property>").matcher(thingType);
        assertThat("vehicle.xml must declare the thingTypeVersion property", version.find(), is(true));

        int latest = 0;
        Matcher targetVersion = Pattern.compile("targetVersion=\"(\\d+)\"").matcher(instructions);
        while (targetVersion.find()) {
            latest = Math.max(latest, Integer.parseInt(targetVersion.group(1)));
        }
        assertThat(Integer.parseInt(version.group(1)), is(latest));
    }

    private static String read(String resource) throws IOException {
        try (InputStream inputStream = ThingTypeVersionTest.class.getResourceAsStream(resource)) {
            return new String(Objects.requireNonNull(inputStream, resource).readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
