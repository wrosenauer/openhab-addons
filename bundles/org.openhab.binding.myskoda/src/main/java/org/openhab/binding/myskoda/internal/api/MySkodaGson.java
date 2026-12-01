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
package org.openhab.binding.myskoda.internal.api;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.myskoda.internal.api.dto.VehicleResponse;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

/**
 * Creates the {@link Gson} instance for the API's DTOs.
 * <p>
 * Gson writes an explicit JSON {@code null} into a field even if the field has a default value, so
 * {@code "state": null} would turn a {@code String state = ""} into null and break every caller
 * that relies on the default. The DTOs therefore get their defaults back after deserialization:
 * a field that is null but has a non-null default in a newly constructed DTO is reset to that
 * default. Fields without a default (declared {@code @Nullable}) stay null.
 *
 * @author Wolfgang Rosenauer - Initial contribution
 */
@NonNullByDefault
public final class MySkodaGson {

    private static final Gson GSON = new GsonBuilder().registerTypeAdapterFactory(new DefaultsRestoringFactory())
            .create();

    private MySkodaGson() {
    }

    public static Gson get() {
        return GSON;
    }

    private static class DefaultsRestoringFactory implements TypeAdapterFactory {

        private static final String DTO_PACKAGE = VehicleResponse.class.getPackageName();

        @Override
        public <T> @Nullable TypeAdapter<T> create(@Nullable Gson gson, @Nullable TypeToken<T> type) {
            if (gson == null || type == null) {
                return null;
            }
            Class<? super T> rawType = type.getRawType();
            if (!DTO_PACKAGE.equals(rawType.getPackageName()) || rawType.isEnum()) {
                return null;
            }
            Constructor<? super T> constructor;
            try {
                // request-only DTOs have no default constructor and need no defaults
                constructor = rawType.getConstructor();
            } catch (NoSuchMethodException e) {
                return null;
            }
            TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
            return new TypeAdapter<T>() {
                @Override
                public void write(JsonWriter out, @Nullable T value) throws IOException {
                    delegate.write(out, value);
                }

                @Override
                public @Nullable T read(JsonReader in) throws IOException {
                    T value = delegate.read(in);
                    if (value != null) {
                        restoreDefaults(value, constructor);
                    }
                    return value;
                }
            };
        }

        private static void restoreDefaults(Object value, Constructor<?> constructor) {
            try {
                Object defaults = constructor.newInstance();
                for (Field field : value.getClass().getFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) {
                        continue;
                    }
                    Object defaultValue = field.get(defaults);
                    if (defaultValue != null && field.get(value) == null) {
                        field.set(value, defaultValue);
                    }
                }
            } catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
                throw new JsonParseException("Could not restore the defaults of " + value.getClass().getName(), e);
            }
        }
    }
}
