package com.pranobkalita.e2e.core.http;

import com.pranobkalita.e2e.core.config.TestConfig;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.ObjectMapperConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.filter.Filter;
import io.restassured.http.ContentType;
import io.restassured.mapper.ObjectMapperType;
import io.restassured.specification.RequestSpecification;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Factory for reusable REST Assured {@link RequestSpecification} instances with
 * shared Jackson serialization, timeouts, {@code X-Request-Id} correlation, SLF4J HTTP logging,
 * and optional pluggable filters (e.g. reporting attachments registered by test runners).
 */
public final class RequestSpecFactory {

    public static final String REQUEST_ID_HEADER = CorrelationIdFilter.REQUEST_ID_HEADER;

    private static final CorrelationIdFilter CORRELATION_ID_FILTER = new CorrelationIdFilter();
    private static final HttpLoggingFilter HTTP_LOGGING_FILTER = new HttpLoggingFilter();
    private static final List<Filter> GLOBAL_EXTRA_FILTERS = new CopyOnWriteArrayList<>();

    private static final RestAssuredConfig REST_ASSURED_CONFIG = RestAssuredConfig.config()
            .objectMapperConfig(ObjectMapperConfig.objectMapperConfig()
                    .defaultObjectMapperType(ObjectMapperType.JACKSON_2)
                    .jackson2ObjectMapperFactory((type, charset) -> JsonMapperFactory.defaultMapper()))
            .httpClient(HttpClientConfig.httpClientConfig()
                    .setParam("http.connection.timeout", TestConfig.connectTimeoutMs())
                    .setParam("http.socket.timeout", TestConfig.socketTimeoutMs()));

    private RequestSpecFactory() {
    }

    /**
     * Registers an additional filter (such as an Allure or Reporting Labs attachment filter)
     * to be applied to all requests created by this factory.
     */
    public static void registerGlobalFilter(Filter filter) {
        if (filter != null && !GLOBAL_EXTRA_FILTERS.contains(filter)) {
            GLOBAL_EXTRA_FILTERS.add(filter);
        }
    }

    public static RequestSpecification defaultSpec() {
        RequestSpecBuilder builder = new RequestSpecBuilder()
                .setBaseUri(TestConfig.baseUrl())
                .setConfig(REST_ASSURED_CONFIG)
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addFilter(CORRELATION_ID_FILTER)
                .addFilter(HTTP_LOGGING_FILTER);
        GLOBAL_EXTRA_FILTERS.forEach(builder::addFilter);
        return builder.build();
    }

    public static RequestSpecification withRequestId(String requestId) {
        return defaultSpec().header(REQUEST_ID_HEADER, requestId);
    }

    public static RequestSpecification withBearerToken(String accessToken) {
        RequestSpecification spec = defaultSpec();
        if (accessToken != null && !accessToken.isBlank()) {
            spec.header("Authorization", "Bearer " + accessToken);
        }
        return spec;
    }

    public static RequestSpecification withBearerTokenAndRequestId(String accessToken, String requestId) {
        RequestSpecification spec = withBearerToken(accessToken);
        if (requestId != null && !requestId.isBlank()) {
            spec.header(REQUEST_ID_HEADER, requestId);
        }
        return spec;
    }
}
