package com.pranobkalita.e2e.core.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Bounded polling helper for eventually consistent endpoints (avoids raw {@code Thread.sleep} calls in tests).
 */
public final class RetryUtils {

    private static final Logger log = LoggerFactory.getLogger(RetryUtils.class);

    private RetryUtils() {
    }

    public static <T> T pollUntil(
            String description,
            Duration timeout,
            Duration pollInterval,
            Supplier<T> supplier,
            Predicate<T> condition
    ) {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        T lastValue = null;
        int attempt = 0;

        while (System.nanoTime() < deadlineNanos) {
            attempt++;
            lastValue = supplier.get();
            if (condition.test(lastValue)) {
                return lastValue;
            }
            log.debug("Polling '{}' attempt {} did not satisfy condition; retrying in {} ms",
                    description, attempt, pollInterval.toMillis());
            try {
                Thread.sleep(pollInterval.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while polling: " + description, e);
            }
        }

        throw new AssertionError(String.format(
                "Timed out after %d ms waiting for '%s' (attempts=%d, lastValue=%s)",
                timeout.toMillis(), description, attempt, lastValue
        ));
    }
}
