package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountResponse(
        UUID id,
        String accountNumber,
        String currency,
        long balanceMinor,
        String status,
        String externalRef,
        Instant closedAt,
        Instant createdAt
) {
}
