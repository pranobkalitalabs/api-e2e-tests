package com.pranobkalita.e2e.ledger.model.request;

public record RegisterRequest(
        String email,
        String password,
        String fullName
) {
}
