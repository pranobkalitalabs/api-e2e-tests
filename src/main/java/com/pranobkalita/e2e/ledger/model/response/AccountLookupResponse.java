package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountLookupResponse(
        String accountNumber,
        String holderName,
        String currency,
        String status
) {
}
