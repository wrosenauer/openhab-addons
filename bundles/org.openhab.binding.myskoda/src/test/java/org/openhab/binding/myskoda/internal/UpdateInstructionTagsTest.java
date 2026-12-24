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
import static org.hamcrest.Matchers.notNullValue;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Makes sure the {@code update-channel} instructions of the latest instruction set give each
 * channel the tags of its channel type. openHAB replaces the tags of an updated channel with the
 * instruction's tags, and with no tags at all if the instruction lists none, so an instruction
 * without {@code <tags>} strips the semantic tags of an existing thing's channel.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
class UpdateInstructionTagsTest {

    private static final List<String> THING_FILES = List.of("active-ventilation-group.xml",
            "auxiliary-heating-group.xml", "bridge.xml", "charging-group.xml", "charging-profile-group.xml",
            "climate-group.xml", "fuel-group.xml", "odometer-group.xml", "position-group.xml", "status-group.xml",
            "vehicle.xml");

    @Test
    void latestUpdateChannelInstructionsListTheChannelTypeTags() throws Exception {
        Map<String, Set<String>> channelTypeTags = new HashMap<>();
        for (String file : THING_FILES) {
            NodeList channelTypes = parse("/OH-INF/thing/" + file).getElementsByTagName("channel-type");
            for (int i = 0; i < channelTypes.getLength(); i++) {
                Element channelType = (Element) channelTypes.item(i);
                channelTypeTags.put("myskoda:" + channelType.getAttribute("id"), tags(channelType));
            }
        }

        NodeList instructionSets = parse("/OH-INF/update/instructions.xml").getElementsByTagName("instruction-set");
        Element latest = null;
        for (int i = 0; i < instructionSets.getLength(); i++) {
            Element instructionSet = (Element) instructionSets.item(i);
            if (latest == null || Integer.parseInt(instructionSet.getAttribute("targetVersion")) > Integer
                    .parseInt(latest.getAttribute("targetVersion"))) {
                latest = instructionSet;
            }
        }
        assertThat(latest, notNullValue());

        NodeList updates = Objects.requireNonNull(latest).getElementsByTagName("update-channel");
        for (int i = 0; i < updates.getLength(); i++) {
            Element update = (Element) updates.item(i);
            String type = update.getElementsByTagName("type").item(0).getTextContent().trim();
            assertThat("unknown channel type " + type, channelTypeTags.containsKey(type), is(true));
            assertThat("tags of update-channel " + update.getAttribute("groupIds") + "#" + update.getAttribute("id"),
                    tags(update), is(Objects.requireNonNull(channelTypeTags.get(type))));
        }
    }

    private static Set<String> tags(Element element) {
        Set<String> tags = new TreeSet<>();
        for (String tagName : List.of("point", "property")) {
            NodeList tagElements = element.getElementsByTagName(tagName);
            for (int i = 0; i < tagElements.getLength(); i++) {
                tags.add(tagName + ":" + tagElements.item(i).getTextContent().trim());
            }
        }
        return tags;
    }

    private static Document parse(String resource) throws Exception {
        try (InputStream inputStream = UpdateInstructionTagsTest.class.getResourceAsStream(resource)) {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(Objects.requireNonNull(inputStream, resource));
        }
    }
}
