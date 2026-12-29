package com.pranobkalita.e2e.runner;

import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * JUnit 5 extension that binds each test name into SLF4J {@link MDC} and logs
 * structured START / PASS / FAIL lifecycle events with elapsed duration.
 */
public final class TestLoggingExtension implements BeforeTestExecutionCallback, AfterTestExecutionCallback {

    private static final Logger log = LoggerFactory.getLogger(TestLoggingExtension.class);
    private static final String MDC_TEST_NAME_KEY = "testName";
    private static final String START_TIME_KEY = "startTimeNanos";

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        String testName = formatTestName(context);
        MDC.put(MDC_TEST_NAME_KEY, testName);
        context.getStore(ExtensionContext.Namespace.create(TestLoggingExtension.class))
                .put(START_TIME_KEY, System.nanoTime());
        log.info("=== START {} ===", testName);
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        String testName = formatTestName(context);
        Long startNanos = context.getStore(ExtensionContext.Namespace.create(TestLoggingExtension.class))
                .remove(START_TIME_KEY, Long.class);
        long elapsedMs = startNanos == null ? -1L : (System.nanoTime() - startNanos) / 1_000_000L;

        if (context.getExecutionException().isPresent()) {
            log.error("=== FAIL  {} ({} ms): {} ===",
                    testName, elapsedMs, context.getExecutionException().get().getMessage());
        } else {
            log.info("=== PASS  {} ({} ms) ===", testName, elapsedMs);
        }
        MDC.remove(MDC_TEST_NAME_KEY);
    }

    private static String formatTestName(ExtensionContext context) {
        String className = context.getTestClass().map(Class::getSimpleName).orElse("UnknownTest");
        String methodName = context.getTestMethod().map(m -> m.getName()).orElse(context.getDisplayName());
        return className + "#" + methodName;
    }
}
