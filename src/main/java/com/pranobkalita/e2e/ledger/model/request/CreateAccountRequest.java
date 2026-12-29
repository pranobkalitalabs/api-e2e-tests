package com.pranobkalita.e2e.ledger.model.request;

public record CreateAccountRequest(
        String currency,
        long initialBalanceMinor,
        String externalRef
) {
}
