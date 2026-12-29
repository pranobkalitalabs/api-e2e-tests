package com.pranobkalita.e2e.core.http;

import com.pranobkalita.e2e.core.config.TestConfig;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.ObjectMapperConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.mapper.ObjectMapperType;
import io.restassured.specification.RequestSpecification;

/**
 * Factory for reusable REST Assured {@link RequestSpecification} instances with
 * shared Jackson serialization, timeouts, {@code X-Request-Id} correlation, and SLF4J HTTP logging.
 */
public final class RequestSpecFactory {

    public static final String REQUEST_ID_HEADER = CorrelationIdFilter.REQUEST_ID_HEADER;

    private static final CorrelationIdFilter CORRELATION_ID_FILTER = new CorrelationIdFilter();
    private static final HttpLoggingFilter HTTP_LOGGING_FILTER = new HttpLoggingFilter();

    private static final RestAssuredConfig REST_ASSURED_CONFIG = RestAssuredConfig.config()
            .objectMapperConfig(ObjectMapperConfig.objectMapperConfig()
                    .defaultObjectMapperType(ObjectMapperType.JACKSON_2)
                    .jackson2ObjectMapperFactory((type, charset) -> JsonMapperFactory.defaultMapper()))
            .httpClient(HttpClientConfig.httpClientConfig()
                    .setParam("http.connection.timeout", TestConfig.connectTimeoutMs())
                    .setParam("http.socket.timeout", TestConfig.socketTimeoutMs()));

    private RequestSpecFactory() {
    }

    public static RequestSpecification defaultSpec() {
        return new RequestSpecBuilder()
                .setBaseUri(TestConfig.baseUrl())
                .setConfig(REST_ASSURED_CONFIG)
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addFilter(CORRELATION_ID_FILTER)
                .addFilter(HTTP_LOGGING_FILTER)
                .build();
    }

    public static RequestSpecification withRequestId(String requestId) {
        return defaultSpec().header(REQUEST_ID_HEADER, requestId);
    }
}
