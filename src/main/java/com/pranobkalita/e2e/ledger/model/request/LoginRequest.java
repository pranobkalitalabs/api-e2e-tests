package com.pranobkalita.e2e.ledger.model.request;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginRequest(
        String identifier,
        String email,
        String password
) {
    public LoginRequest(String email, String password) {
        this(null, email, password);
    }

    public static LoginRequest withIdentifier(String identifier, String password) {
        return new LoginRequest(identifier, null, password);
    }
}
