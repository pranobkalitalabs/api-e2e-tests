package com.pranobkalita.e2e.ledger.model.request;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CreateTransferRequest(
        String endToEndId,
        UUID sourceAccountId,
        UUID destinationAccountId,
        String destinationAccountNumber,
        long amountMinor,
        String currency,
        String description
) {
    public CreateTransferRequest(
            String endToEndId,
            UUID sourceAccountId,
            UUID destinationAccountId,
            long amountMinor,
            String currency,
            String description
    ) {
        this(endToEndId, sourceAccountId, destinationAccountId, null, amountMinor, currency, description);
    }
}
