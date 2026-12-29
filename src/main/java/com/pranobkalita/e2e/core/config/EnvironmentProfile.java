package com.pranobkalita.e2e.core.config;

/**
 * Target environment profile for E2E and load test execution.
 */
public enum EnvironmentProfile {
    LOCAL("http://localhost:8080"),
    DEV("http://localhost:8080"),
    STAGING("http://localhost:8080"),
    PROD("http://localhost:8080");

    private final String defaultBaseUrl;

    EnvironmentProfile(String defaultBaseUrl) {
        this.defaultBaseUrl = defaultBaseUrl;
    }

    public String defaultBaseUrl() {
        return defaultBaseUrl;
    }

    public static EnvironmentProfile parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return LOCAL;
        }
        return EnvironmentProfile.valueOf(raw.trim().toUpperCase());
    }
}
