package com.pranobkalita.e2e.ledger.client;

/**
 * Centralized HTTP route constants for {@code ledger-api}.
 */
public final class LedgerEndpoints {

    public static final String HEALTH = "/actuator/health";
    public static final String LIVENESS = "/actuator/health/liveness";
    public static final String READINESS = "/actuator/health/readiness";
    public static final String PROMETHEUS = "/actuator/prometheus";

    public static final String AUTH_REGISTER = "/v1/auth/register";
    public static final String AUTH_LOGIN = "/v1/auth/login";
    public static final String AUTH_ME = "/v1/auth/me";
    public static final String AUTH_ME_KYC = "/v1/auth/me/kyc";
    public static final String AUTH_USERNAME_AVAILABLE = "/v1/auth/username-available";

    public static final String ACCOUNTS = "/v1/accounts";
    public static final String ACCOUNT_BY_ID = "/v1/accounts/{id}";
    public static final String ACCOUNT_STATUS = "/v1/accounts/{id}/status";
    public static final String ACCOUNT_POSTINGS = "/v1/accounts/{id}/postings";
    public static final String ACCOUNT_LOOKUP = "/v1/accounts/lookup";

    public static final String TRANSFERS = "/v1/transfers";

    public static final String JOURNAL_ENTRY_BY_ID = "/v1/journal-entries/{id}";
    public static final String JOURNAL_ENTRY_REVERSE = "/v1/journal-entries/{id}/reverse";

    public static final String NOTIFICATIONS = "/v1/notifications";
    public static final String NOTIFICATION_MARK_READ = "/v1/notifications/{id}/read";
    public static final String NOTIFICATIONS_READ_ALL = "/v1/notifications/read-all";

    private LedgerEndpoints() {
    }
}
