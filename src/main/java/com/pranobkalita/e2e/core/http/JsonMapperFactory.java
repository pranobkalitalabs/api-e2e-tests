package com.pranobkalita.e2e.core.http;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Central Jackson {@link ObjectMapper} configured for black-box HTTP contract resilience.
 */
public final class JsonMapperFactory {

    private static final ObjectMapper INSTANCE = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private JsonMapperFactory() {
    }

    public static ObjectMapper defaultMapper() {
        return INSTANCE;
    }
}
