package com.pranobkalita.e2e.core.config;

/**
 * Environment-variable and JVM system-property driven configuration for all black-box
 * E2E and Gatling load suites. System properties take precedence over environment variables.
 */
public final class TestConfig {

    private static final int DEFAULT_LOAD_USERS = 10;
    private static final int DEFAULT_LOAD_DURATION_SECONDS = 30;
    private static final int DEFAULT_LOAD_P95_SLA_MS = 500;
    private static final double DEFAULT_LOAD_MAX_FAILURE_PERCENT = 0.0;
    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 5_000;
    private static final int DEFAULT_SOCKET_TIMEOUT_MS = 15_000;
    private static final boolean DEFAULT_LOG_HTTP_BODIES = false;

    private TestConfig() {
    }

    public static EnvironmentProfile environment() {
        return EnvironmentProfile.parse(read("TEST_ENV", "LOCAL"));
    }

    public static String baseUrl() {
        String raw = read("BASE_URL", environment().defaultBaseUrl()).trim();
        return raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
    }

    public static int loadUsers() {
        return readInt("LOAD_USERS", DEFAULT_LOAD_USERS);
    }

    public static int loadDurationSeconds() {
        return readInt("LOAD_DURATION_SECONDS", DEFAULT_LOAD_DURATION_SECONDS);
    }

    public static int loadP95SlaMs() {
        return readInt("LOAD_P95_SLA_MS", DEFAULT_LOAD_P95_SLA_MS);
    }

    public static double loadMaxFailurePercent() {
        return readDouble("LOAD_MAX_FAILURE_PERCENT", DEFAULT_LOAD_MAX_FAILURE_PERCENT);
    }

    public static int connectTimeoutMs() {
        return readInt("CONNECT_TIMEOUT_MS", DEFAULT_CONNECT_TIMEOUT_MS);
    }

    public static int socketTimeoutMs() {
        return readInt("SOCKET_TIMEOUT_MS", DEFAULT_SOCKET_TIMEOUT_MS);
    }

    public static boolean logHttpBodies() {
        return readBoolean("LOG_HTTP_BODIES", DEFAULT_LOG_HTTP_BODIES);
    }

    private static String read(String key, String defaultValue) {
        String sysProp = System.getProperty(key);
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp;
        }
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) {
            return env;
        }
        return defaultValue;
    }

    private static int readInt(String key, int defaultValue) {
        String value = read(key, null);
        return value == null ? defaultValue : Integer.parseInt(value.trim());
    }

    private static double readDouble(String key, double defaultValue) {
        String value = read(key, null);
        return value == null ? defaultValue : Double.parseDouble(value.trim());
    }

    private static boolean readBoolean(String key, boolean defaultValue) {
        String value = read(key, null);
        return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
    }
}
