package com.pranobkalita.e2e.core.http;

import com.pranobkalita.e2e.core.config.TestConfig;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.http.Header;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Structured SLF4J HTTP logger for REST Assured.
 * <ul>
 *     <li>Logs concise one-line summaries at {@code INFO} for every HTTP call.</li>
 *     <li>Logs redacted headers and bodies at {@code DEBUG} (or automatically on {@code 5xx} / when {@code LOG_HTTP_BODIES=true}).</li>
 *     <li>Redacts sensitive headers ({@code Authorization}, {@code X-Api-Key}, {@code Cookie}, {@code Set-Cookie}).</li>
 * </ul>
 */
public final class HttpLoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(HttpLoggingFilter.class);

    private static final Set<String> SENSITIVE_HEADERS = Set.of(
            "authorization",
            "x-api-key",
            "cookie",
            "set-cookie",
            "proxy-authorization"
    );

    private static final int MAX_BODY_LOG_CHARS = 2_000;

    @Override
    public Response filter(
            FilterableRequestSpecification requestSpec,
            FilterableResponseSpecification responseSpec,
            FilterContext ctx
    ) {
        long startNanos = System.nanoTime();
        Response response = ctx.next(requestSpec, responseSpec);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

        int status = response.statusCode();
        String method = requestSpec.getMethod();
        String uri = requestSpec.getURI();

        if (status >= 500) {
            log.error("HTTP {} {} -> {} ({} ms)", method, uri, status, elapsedMs);
            logDetailsAtWarn(requestSpec, response);
        } else {
            log.info("HTTP {} {} -> {} ({} ms)", method, uri, status, elapsedMs);
            if (log.isDebugEnabled() || TestConfig.logHttpBodies()) {
                logDetailsAtDebug(requestSpec, response);
            }
        }
        return response;
    }

    private static void logDetailsAtDebug(FilterableRequestSpecification req, Response res) {
        log.debug("  REQ headers={} body={}", formatHeaders(req.getHeaders().asList()), truncate(req.getBody()));
        log.debug("  RES headers={} body={}", formatHeaders(res.getHeaders().asList()), truncate(res.getBody().asString()));
    }

    private static void logDetailsAtWarn(FilterableRequestSpecification req, Response res) {
        log.warn("  REQ headers={} body={}", formatHeaders(req.getHeaders().asList()), truncate(req.getBody()));
        log.warn("  RES headers={} body={}", formatHeaders(res.getHeaders().asList()), truncate(res.getBody().asString()));
    }

    private static String formatHeaders(java.util.List<Header> headers) {
        return headers.stream()
                .map(h -> h.getName() + "=" + (isSensitive(h.getName()) ? "***REDACTED***" : h.getValue()))
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static boolean isSensitive(String headerName) {
        return headerName != null && SENSITIVE_HEADERS.contains(headerName.toLowerCase());
    }

    private static String truncate(Object body) {
        if (body == null) {
            return "<empty>";
        }
        String text = body.toString();
        if (text.length() <= MAX_BODY_LOG_CHARS) {
            return text;
        }
        return text.substring(0, MAX_BODY_LOG_CHARS) + "... [truncated " + (text.length() - MAX_BODY_LOG_CHARS) + " chars]";
    }
}
