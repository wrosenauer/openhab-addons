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

import static org.openhab.binding.myskoda.internal.MySkodaBindingConstants.*;

import java.util.Set;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.openhab.binding.myskoda.internal.api.MySkodaApiClient;
import org.openhab.binding.myskoda.internal.handler.MySkodaAccountHandler;
import org.openhab.binding.myskoda.internal.handler.MySkodaVehicleHandler;
import org.openhab.core.io.net.http.HttpClientFactory;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingTypeUID;
import org.openhab.core.thing.binding.BaseThingHandlerFactory;
import org.openhab.core.thing.binding.ThingHandler;
import org.openhab.core.thing.binding.ThingHandlerFactory;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link MySkodaHandlerFactory} is responsible for creating things and thing handlers.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
@Component(configurationPid = "binding.myskoda", service = ThingHandlerFactory.class)
public class MySkodaHandlerFactory extends BaseThingHandlerFactory {

    private static final Set<ThingTypeUID> SUPPORTED_THING_TYPES_UIDS = Set.of(THING_TYPE_ACCOUNT, THING_TYPE_VEHICLE);

    private final Logger logger = LoggerFactory.getLogger(MySkodaHandlerFactory.class);
    private final HttpClient httpClient;
    private final MySkodaStateDescriptionProvider stateDescriptionProvider;

    @Activate
    public MySkodaHandlerFactory(final @Reference HttpClientFactory httpClientFactory,
            final @Reference MySkodaStateDescriptionProvider stateDescriptionProvider) {
        // a dedicated client, see MySkodaApiClient.prepareHttpClient
        this.httpClient = httpClientFactory.createHttpClient(BINDING_ID);
        try {
            httpClient.start();
        } catch (Exception e) {
            throw new IllegalStateException("Could not start the MySkoda HTTP client", e);
        }
        MySkodaApiClient.prepareHttpClient(httpClient);
        this.stateDescriptionProvider = stateDescriptionProvider;
    }

    @Override
    @Deactivate
    protected void deactivate(ComponentContext componentContext) {
        try {
            httpClient.stop();
        } catch (Exception e) {
            logger.debug("Could not stop the MySkoda HTTP client: {}", e.getMessage());
        }
        super.deactivate(componentContext);
    }

    @Override
    public boolean supportsThingType(ThingTypeUID thingTypeUID) {
        return SUPPORTED_THING_TYPES_UIDS.contains(thingTypeUID);
    }

    @Override
    protected @Nullable ThingHandler createHandler(Thing thing) {
        ThingTypeUID thingTypeUID = thing.getThingTypeUID();

        if (THING_TYPE_ACCOUNT.equals(thingTypeUID)) {
            return new MySkodaAccountHandler((Bridge) thing, httpClient);
        } else if (THING_TYPE_VEHICLE.equals(thingTypeUID)) {
            return new MySkodaVehicleHandler(thing, stateDescriptionProvider);
        }

        return null;
    }
}
