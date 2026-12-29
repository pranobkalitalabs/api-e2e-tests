package com.pranobkalita.e2e.core.http;

import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;
import org.slf4j.MDC;

import java.util.UUID;

/**
 * Ensures every outbound HTTP request carries an {@code X-Request-Id} header and
 * binds it to SLF4J {@link MDC} for 1:1 correlation with server logs.
 */
public final class CorrelationIdFilter implements Filter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID_KEY = "requestId";

    @Override
    public Response filter(
            FilterableRequestSpecification requestSpec,
            FilterableResponseSpecification responseSpec,
            FilterContext ctx
    ) {
        String requestId = requestSpec.getHeaders().hasHeaderWithName(REQUEST_ID_HEADER)
                ? requestSpec.getHeaders().getValue(REQUEST_ID_HEADER)
                : UUID.randomUUID().toString();

        if (!requestSpec.getHeaders().hasHeaderWithName(REQUEST_ID_HEADER)) {
            requestSpec.header(REQUEST_ID_HEADER, requestId);
        }

        String previous = MDC.get(MDC_REQUEST_ID_KEY);
        MDC.put(MDC_REQUEST_ID_KEY, requestId);
        try {
            return ctx.next(requestSpec, responseSpec);
        } finally {
            if (previous == null) {
                MDC.remove(MDC_REQUEST_ID_KEY);
            } else {
                MDC.put(MDC_REQUEST_ID_KEY, previous);
            }
        }
    }
}
