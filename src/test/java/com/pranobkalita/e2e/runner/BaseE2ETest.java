package com.pranobkalita.e2e.runner;

import com.pranobkalita.e2e.core.config.TestConfig;
import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import io.qameta.allure.restassured.AllureRestAssured;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Base class for all functional E2E tests providing unified SLF4J lifecycle logging,
 * Allure HTTP request/response attachment capture, and environment metadata.
 */
@ExtendWith(TestLoggingExtension.class)
public abstract class BaseE2ETest {

    private static final Logger log = LoggerFactory.getLogger(BaseE2ETest.class);
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    static {
        RequestSpecFactory.registerGlobalFilter(new AllureRestAssured());
    }

    @BeforeAll
    static void initializeReportingContext() {
        log.info("Target environment={} baseUrl={}", TestConfig.environment(), TestConfig.baseUrl());
        if (INITIALIZED.compareAndSet(false, true)) {
            writeAllureEnvironmentMetadata();
        }
    }

    private static void writeAllureEnvironmentMetadata() {
        Path resultsDir = Path.of(System.getProperty("allure.results.directory", "target/allure-results"));
        try {
            Files.createDirectories(resultsDir);
            Properties props = new Properties();
            props.setProperty("Environment", TestConfig.environment().name());
            props.setProperty("BaseURL", TestConfig.baseUrl());
            props.setProperty("JavaVersion", System.getProperty("java.version", "21"));
            try (OutputStream out = Files.newOutputStream(resultsDir.resolve("environment.properties"))) {
                props.store(out, "API E2E Test Execution Environment");
            }
        } catch (IOException e) {
            log.warn("Could not write Allure environment.properties to {}: {}", resultsDir, e.getMessage());
        }
    }
}
