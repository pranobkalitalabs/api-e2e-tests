package com.pranobkalita.e2e.runner;

/**
 * Standard JUnit 5 tag constants for filtering test execution in local and CI runs
 * (e.g. {@code mvn -B test -Dgroups=smoke}).
 */
public final class TestTags {

    public static final String SMOKE = "smoke";
    public static final String REGRESSION = "regression";
    public static final String NEGATIVE = "negative";
    public static final String OBSERVABILITY = "observability";

    private TestTags() {
    }
}
