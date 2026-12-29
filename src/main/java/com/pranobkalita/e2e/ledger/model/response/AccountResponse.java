package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountResponse(
        UUID id,
        String currency,
        long balanceMinor,
        String status,
        String externalRef
) {
}
