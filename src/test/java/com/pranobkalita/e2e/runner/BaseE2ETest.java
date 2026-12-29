package com.pranobkalita.e2e.runner;

import com.pranobkalita.e2e.core.config.TestConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Base class for all functional E2E tests providing unified SLF4J lifecycle logging
 * and target environment banners.
 */
@ExtendWith(TestLoggingExtension.class)
public abstract class BaseE2ETest {

    private static final Logger log = LoggerFactory.getLogger(BaseE2ETest.class);

    @BeforeAll
    static void logTargetEnvironment() {
        log.info("Target environment={} baseUrl={}", TestConfig.environment(), TestConfig.baseUrl());
    }
}
