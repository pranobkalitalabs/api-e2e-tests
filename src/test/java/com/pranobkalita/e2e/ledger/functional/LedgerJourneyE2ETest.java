package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.JournalEntryResponse;
import com.pranobkalita.e2e.ledger.model.response.PagedPostingsResponse;
import com.pranobkalita.e2e.ledger.model.response.PostingResponse;
import com.pranobkalita.e2e.ledger.model.response.TransferResponse;
import com.pranobkalita.e2e.runner.BaseE2ETest;
import com.pranobkalita.e2e.runner.TestTags;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag(TestTags.SMOKE)
@Tag(TestTags.REGRESSION)
@DisplayName("Core Ledger End-to-End Money Lifecycle Journey")
class LedgerJourneyE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @DisplayName("Full lifecycle: accounts -> transfer -> replay -> 409 conflict -> statement -> reversal -> freeze/unfreeze")
    void fullMoneyLifecycleJourney() {
        // 1. Create isolated source & destination accounts
        AccountResponse source = client.createAccount("USD", 10_000L, "e2e-src");
        AccountResponse destination = client.createAccount("USD", 2_500L, "e2e-dst");

        assertThat(source.id()).isNotNull();
        assertThat(source.currency()).isEqualTo("USD");
        assertThat(source.balanceMinor()).isEqualTo(10_000L);
        assertThat(source.status()).isEqualTo("ACTIVE");

        assertThat(destination.id()).isNotNull();
        assertThat(destination.balanceMinor()).isEqualTo(2_500L);
        assertThat(destination.status()).isEqualTo("ACTIVE");

        // 2. Execute first transfer
        String transferKey1 = IdGenerator.idempotencyKey("xfer");
        CreateTransferRequest transfer1Req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 3_000L, "USD", "e2e-t1", "Primary E2E transfer"
        );

        Response transfer1Raw = client.createTransferRaw(transferKey1, transfer1Req);
        assertThat(transfer1Raw.statusCode()).isEqualTo(201);
        assertThat(transfer1Raw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();

        TransferResponse transfer1 = transfer1Raw.as(TransferResponse.class);
        assertThat(transfer1.journalEntryId()).isNotNull();
        assertThat(transfer1.status()).isEqualTo("POSTED");
        assertThat(transfer1.postings()).hasSize(2);
        assertBalancedPostings(transfer1.postings(), source.id(), destination.id(), 3_000L);

        // 3. Verify journal entry lookup and updated balances
        JournalEntryResponse fetchedEntry = client.getJournalEntry(transfer1.journalEntryId());
        assertThat(fetchedEntry.id()).isEqualTo(transfer1.journalEntryId());
        assertThat(fetchedEntry.status()).isEqualTo("POSTED");
        assertThat(fetchedEntry.reversedEntryId()).isNull();
        assertThat(fetchedEntry.postings()).hasSize(2);

        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(7_000L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(5_500L);

        // 4. Idempotent replay (identical key + payload -> 201 + Idempotency-Replayed: true, no double-debit)
        Response replayRaw = client.createTransferRaw(transferKey1, transfer1Req);
        assertThat(replayRaw.statusCode()).isEqualTo(201);
        assertThat(replayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER)).isEqualToIgnoringCase("true");
        assertThat(replayRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();

        TransferResponse replayBody = replayRaw.as(TransferResponse.class);
        assertThat(replayBody.journalEntryId()).isEqualTo(transfer1.journalEntryId());
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(7_000L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(5_500L);

        // 5. Altered payload with same Idempotency-Key -> 409 Conflict
        CreateTransferRequest conflictingReq = LedgerDataFactory.transferWithEndToEndId(
                transfer1Req.endToEndId(),
                source.id(),
                destination.id(),
                3_500L,
                "USD",
                "Altered amount with reused key"
        );
        Response conflictRaw = client.createTransferRaw(transferKey1, conflictingReq);
        assertThat(conflictRaw.statusCode()).isEqualTo(409);
        assertThat(conflictRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse conflictProblem = conflictRaw.as(ProblemDetailResponse.class);
        assertThat(conflictProblem.requestId()).isNotBlank();

        // 6. Execute a second transfer and verify paginated account statement (newest-first)
        CreateTransferRequest transfer2Req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 1_000L, "USD", "e2e-t2", "Second E2E transfer for statement ordering"
        );
        client.createTransfer(IdGenerator.idempotencyKey("xfer"), transfer2Req);
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(6_000L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(6_500L);

        PagedPostingsResponse statement = client.getAccountPostings(source.id(), 0, 10);
        assertThat(statement.totalElements()).isGreaterThanOrEqualTo(2);
        assertThat(statement.totalPages()).isGreaterThanOrEqualTo(1);
        assertThat(statement.postings()).hasSizeGreaterThanOrEqualTo(2);
        assertThat(statement.postings().get(0).amountMinor()).isEqualTo(1_000L);
        assertThat(statement.postings().get(1).amountMinor()).isEqualTo(3_000L);

        // 7. Compensating reversal of transfer 1
        String reversalKey = IdGenerator.idempotencyKey("rev");
        Response reversalRaw = client.reverseJournalEntryRaw(
                transfer1.journalEntryId(),
                reversalKey,
                "Customer dispute refund"
        );
        assertThat(reversalRaw.statusCode()).isEqualTo(201);
        assertThat(reversalRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();

        JournalEntryResponse reversalEntry = reversalRaw.as(JournalEntryResponse.class);
        assertThat(reversalEntry.id()).isNotNull();
        assertThat(reversalEntry.reversedEntryId()).isEqualTo(transfer1.journalEntryId());

        // Balances restored by 3_000
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(9_000L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(3_500L);

        // Original journal entry marked REVERSED
        JournalEntryResponse originalAfterReversal = client.getJournalEntry(transfer1.journalEntryId());
        assertThat(originalAfterReversal.status()).isEqualTo("REVERSED");

        // 8. Reversal idempotent replay -> 201 + Idempotency-Replayed: true
        Response reversalReplayRaw = client.reverseJournalEntryRaw(
                transfer1.journalEntryId(),
                reversalKey,
                "Customer dispute refund"
        );
        assertThat(reversalReplayRaw.statusCode()).isEqualTo(201);
        assertThat(reversalReplayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER))
                .isEqualToIgnoringCase("true");
        JournalEntryResponse reversalReplay = reversalReplayRaw.as(JournalEntryResponse.class);
        assertThat(reversalReplay.id()).isEqualTo(reversalEntry.id());
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(9_000L);

        // 9. Second reversal of already-reversed entry with new Idempotency-Key -> 409 Conflict
        Response duplicateReversalRaw = client.reverseJournalEntryRaw(
                transfer1.journalEntryId(),
                IdGenerator.idempotencyKey("rev-dup"),
                "Duplicate reversal attempt"
        );
        assertThat(duplicateReversalRaw.statusCode()).isEqualTo(409);

        // 10. Reversing a reversal entry -> 422 REVERSAL_NOT_ALLOWED
        Response reverseReversalRaw = client.reverseJournalEntryRaw(
                reversalEntry.id(),
                IdGenerator.idempotencyKey("rev-of-rev"),
                "Cannot reverse a reversal"
        );
        assertThat(reverseReversalRaw.statusCode()).isEqualTo(422);
        ProblemDetailResponse reverseReversalProblem = reverseReversalRaw.as(ProblemDetailResponse.class);
        assertThat(reverseReversalProblem.errorCode()).isEqualTo("REVERSAL_NOT_ALLOWED");
        assertThat(reverseReversalProblem.requestId()).isNotBlank();

        // 11. Freeze source account -> transfer fails with 422 ACCOUNT_FROZEN
        AccountResponse frozen = client.updateAccountStatus(source.id(), "FROZEN");
        assertThat(frozen.status()).isEqualTo("FROZEN");

        CreateTransferRequest whileFrozenReq = LedgerDataFactory.transfer(
                source.id(), destination.id(), 500L, "USD", "e2e-frz", "Should fail while frozen"
        );
        Response frozenTransferRaw = client.createTransferRaw(IdGenerator.idempotencyKey("xfer-frz"), whileFrozenReq);
        assertThat(frozenTransferRaw.statusCode()).isEqualTo(422);
        ProblemDetailResponse frozenProblem = frozenTransferRaw.as(ProblemDetailResponse.class);
        assertThat(frozenProblem.errorCode()).isEqualTo("ACCOUNT_FROZEN");
        assertThat(frozenProblem.requestId()).isNotBlank();

        // 12. Unfreeze source account -> transfer succeeds with 201
        AccountResponse unfrozen = client.updateAccountStatus(source.id(), "ACTIVE");
        assertThat(unfrozen.status()).isEqualTo("ACTIVE");

        CreateTransferRequest afterUnfreezeReq = LedgerDataFactory.transfer(
                source.id(), destination.id(), 500L, "USD", "e2e-unfrz", "Succeeds after unfreeze"
        );
        TransferResponse afterUnfreeze = client.createTransfer(IdGenerator.idempotencyKey("xfer-unfrz"), afterUnfreezeReq);
        assertThat(afterUnfreeze.status()).isEqualTo("POSTED");
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(8_500L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(4_000L);
    }

    private static void assertBalancedPostings(
            List<PostingResponse> postings,
            UUID expectedDebitAccountId,
            UUID expectedCreditAccountId,
            long expectedAmountMinor
    ) {
        PostingResponse debit = postings.stream()
                .filter(p -> "DEBIT".equalsIgnoreCase(p.direction()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected a DEBIT posting in " + postings));

        PostingResponse credit = postings.stream()
                .filter(p -> "CREDIT".equalsIgnoreCase(p.direction()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected a CREDIT posting in " + postings));

        assertThat(debit.accountId()).isEqualTo(expectedDebitAccountId);
        assertThat(debit.amountMinor()).isEqualTo(expectedAmountMinor);
        assertThat(credit.accountId()).isEqualTo(expectedCreditAccountId);
        assertThat(credit.amountMinor()).isEqualTo(expectedAmountMinor);
    }
}
