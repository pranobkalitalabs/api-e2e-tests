package com.pranobkalita.e2e.runner;

import io.qameta.allure.Allure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unified step & parameter reporter for E2E tests.
 * Nests HTTP request/response attachments inside readable business steps in Allure
 * and emits matching structured {@code STEP:} entries to SLF4J / MDC logs.
 */
public final class StepLogger {

    private static final Logger log = LoggerFactory.getLogger(StepLogger.class);

    private StepLogger() {
    }

    public static void step(String description, Runnable action) {
        log.info("STEP: {}", description);
        Allure.step(description, action::run);
    }

    public static <T> T step(String description, Allure.ThrowableRunnable<T> action) {
        log.info("STEP: {}", description);
        return Allure.step(description, action);
    }

    public static void param(String name, Object value) {
        String formatted = String.valueOf(value);
        log.debug("PARAM: {}={}", name, formatted);
        Allure.parameter(name, formatted);
    }
}
