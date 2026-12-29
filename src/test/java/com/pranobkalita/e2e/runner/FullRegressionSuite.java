package com.pranobkalita.e2e.runner;

import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

/**
 * Full functional E2E regression suite ({@code mvn -B test -Dtest=FullRegressionSuite}).
 */
@Suite
@SuiteDisplayName("API E2E Full Regression Suite")
@SelectPackages("com.pranobkalita.e2e")
@IncludeTags({TestTags.SMOKE, TestTags.REGRESSION, TestTags.NEGATIVE, TestTags.OBSERVABILITY})
public class FullRegressionSuite {
}
