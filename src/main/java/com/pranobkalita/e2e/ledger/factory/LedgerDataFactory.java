package com.pranobkalita.e2e.ledger.factory;

import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.model.request.CreateAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;

import java.util.UUID;

/**
 * Reusable test-data factory for {@code ledger-api} request payloads.
 */
public final class LedgerDataFactory {

    private LedgerDataFactory() {
    }

    public static CreateAccountRequest account(String currency, long initialBalanceMinor, String refPrefix) {
        return new CreateAccountRequest(currency, initialBalanceMinor, IdGenerator.externalRef(refPrefix));
    }

    public static CreateTransferRequest transfer(
            UUID sourceAccountId,
            UUID destinationAccountId,
            long amountMinor,
            String currency,
            String e2ePrefix,
            String description
    ) {
        return new CreateTransferRequest(
                IdGenerator.endToEndId(e2ePrefix),
                sourceAccountId,
                destinationAccountId,
                amountMinor,
                currency,
                description
        );
    }

    public static CreateTransferRequest transferWithEndToEndId(
            String endToEndId,
            UUID sourceAccountId,
            UUID destinationAccountId,
            long amountMinor,
            String currency,
            String description
    ) {
        return new CreateTransferRequest(
                endToEndId,
                sourceAccountId,
                destinationAccountId,
                amountMinor,
                currency,
                description
        );
    }
}
