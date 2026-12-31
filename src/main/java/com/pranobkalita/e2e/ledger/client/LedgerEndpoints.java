package com.pranobkalita.e2e.ledger.client;

/**
 * Centralized HTTP route constants for {@code ledger-api}.
 */
public final class LedgerEndpoints {

    public static final String HEALTH = "/actuator/health";
    public static final String READINESS = "/actuator/health/readiness";
    public static final String PROMETHEUS = "/actuator/prometheus";

    public static final String AUTH_REGISTER = "/v1/auth/register";
    public static final String AUTH_LOGIN = "/v1/auth/login";
    public static final String AUTH_ME = "/v1/auth/me";

    public static final String ACCOUNTS = "/v1/accounts";
    public static final String ACCOUNT_BY_ID = "/v1/accounts/{id}";
    public static final String ACCOUNT_STATUS = "/v1/accounts/{id}/status";
    public static final String ACCOUNT_POSTINGS = "/v1/accounts/{id}/postings";

    public static final String TRANSFERS = "/v1/transfers";

    public static final String JOURNAL_ENTRY_BY_ID = "/v1/journal-entries/{id}";
    public static final String JOURNAL_ENTRY_REVERSE = "/v1/journal-entries/{id}/reverse";

    private LedgerEndpoints() {
    }
}
