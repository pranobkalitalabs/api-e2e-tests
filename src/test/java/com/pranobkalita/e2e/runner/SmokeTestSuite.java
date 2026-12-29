package com.pranobkalita.e2e.runner;

import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

/**
 * Fast smoke gate suite ({@code mvn -B test -Dtest=SmokeTestSuite} or {@code mvn -B test -Dgroups=smoke}).
 */
@Suite
@SuiteDisplayName("API E2E Smoke Suite")
@SelectPackages("com.pranobkalita.e2e")
@IncludeTags(TestTags.SMOKE)
public class SmokeTestSuite {
}
