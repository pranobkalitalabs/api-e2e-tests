package com.pranobkalita.e2e.ledger.model.request;

import java.util.UUID;

public record CreateTransferRequest(
        String endToEndId,
        UUID sourceAccountId,
        UUID destinationAccountId,
        long amountMinor,
        String currency,
        String description
) {
}
