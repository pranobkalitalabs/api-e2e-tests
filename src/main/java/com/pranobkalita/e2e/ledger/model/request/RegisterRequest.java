package com.pranobkalita.e2e.ledger.model.request;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RegisterRequest(
        String email,
        String password,
        String fullName,
        String username
) {
    public RegisterRequest(String email, String password, String fullName) {
        this(email, password, fullName, null);
    }
}
