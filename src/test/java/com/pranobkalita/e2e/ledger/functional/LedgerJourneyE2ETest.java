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
import com.pranobkalita.e2e.runner.StepLogger;
import com.pranobkalita.e2e.runner.TestTags;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Double-Entry Money Lifecycle")
@Tag(TestTags.SMOKE)
@Tag(TestTags.REGRESSION)
@DisplayName("Core Ledger End-to-End Money Lifecycle Journey")
class LedgerJourneyE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @Story("End-to-end accounts, transfers, idempotency, statements, reversals, and freeze/unfreeze")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Full lifecycle: accounts -> transfer -> replay -> 409 conflict -> statement -> reversal -> freeze/unfreeze")
    @Description("Verifies the complete double-entry ledger lifecycle end-to-end: "
            + "(1) create active USD source (10,000) & destination (2,500) accounts; "
            + "(2) post a 3,000 transfer expecting 201 POSTED with balanced DEBIT/CREDIT postings; "
            + "(3) verify journal entry lookup & updated balances (7,000 / 5,500); "
            + "(4) replay identical transfer expecting 201 + Idempotency-Replayed=true without double-debit; "
            + "(5) reuse key with altered amount expecting 409 Conflict; "
            + "(6) post a 1,000 transfer and verify newest-first paginated statement; "
            + "(7) reverse transfer 1 expecting 201, restored balances (9,000 / 3,500), and original status=REVERSED; "
            + "(8) replay reversal expecting 201 + Idempotency-Replayed=true; "
            + "(9) attempt duplicate reversal with new key expecting 409; "
            + "(10) attempt to reverse the reversal expecting 422 REVERSAL_NOT_ALLOWED; "
            + "(11) freeze source account expecting 422 ACCOUNT_FROZEN on transfer; "
            + "(12) unfreeze source account expecting 201 POSTED and final balances 8,500 / 4,000.")
    void fullMoneyLifecycleJourney() {
        StepLogger.param("currency", "USD");
        StepLogger.param("sourceInitialBalanceMinor", 10_000L);
        StepLogger.param("destinationInitialBalanceMinor", 2_500L);
        StepLogger.param("primaryTransferMinor", 3_000L);

        // 1. Create isolated source & destination accounts
        AccountResponse source = StepLogger.step(
                "1. Given an active USD source account funded with 10,000 minor units",
                () -> {
                    AccountResponse acc = client.createAccount("USD", 10_000L, "e2e-src");
                    assertThat(acc.id()).as("Expected non-null source account ID").isNotNull();
                    assertThat(acc.currency()).as("Expected source currency USD").isEqualTo("USD");
                    assertThat(acc.balanceMinor()).as("Expected source initial balance 10,000").isEqualTo(10_000L);
                    assertThat(acc.status()).as("Expected source status ACTIVE").isEqualTo("ACTIVE");
                    return acc;
                }
        );

        AccountResponse destination = StepLogger.step(
                "1b. Given an active USD destination account funded with 2,500 minor units",
                () -> {
                    AccountResponse acc = client.createAccount("USD", 2_500L, "e2e-dst");
                    assertThat(acc.id()).as("Expected non-null destination account ID").isNotNull();
                    assertThat(acc.balanceMinor()).as("Expected destination initial balance 2,500").isEqualTo(2_500L);
                    assertThat(acc.status()).as("Expected destination status ACTIVE").isEqualTo("ACTIVE");
                    return acc;
                }
        );

        // 2. Execute first transfer
        String transferKey1 = IdGenerator.idempotencyKey("xfer");
        CreateTransferRequest transfer1Req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 3_000L, "USD", "e2e-t1", "Primary E2E transfer"
        );

        TransferResponse transfer1 = StepLogger.step(
                "2. When posting a 3,000 USD transfer -> Expect 201 POSTED with balanced DEBIT/CREDIT postings",
                () -> {
                    Response raw = client.createTransferRaw(transferKey1, transfer1Req);
                    assertThat(raw.statusCode()).as("Expected HTTP 201 Created for valid transfer").isEqualTo(201);
                    assertThat(raw.header(RequestSpecFactory.REQUEST_ID_HEADER))
                            .as("Expected non-blank X-Request-Id header")
                            .isNotBlank();

                    TransferResponse body = raw.as(TransferResponse.class);
                    assertThat(body.journalEntryId()).as("Expected non-null journalEntryId").isNotNull();
                    assertThat(body.status()).as("Expected transfer status POSTED").isEqualTo("POSTED");
                    assertThat(body.postings()).as("Expected exactly 2 double-entry postings").hasSize(2);
                    assertBalancedPostings(body.postings(), source.id(), destination.id(), 3_000L);
                    return body;
                }
        );

        // 3. Verify journal entry lookup and updated balances
        StepLogger.step(
                "3. Then GET journal entry is POSTED and balances update to source=7,000, dest=5,500",
                () -> {
                    JournalEntryResponse fetchedEntry = client.getJournalEntry(transfer1.journalEntryId());
                    assertThat(fetchedEntry.id()).as("Expected matching journal entry ID").isEqualTo(transfer1.journalEntryId());
                    assertThat(fetchedEntry.status()).as("Expected journal entry status POSTED").isEqualTo("POSTED");
                    assertThat(fetchedEntry.reversedEntryId()).as("Expected reversedEntryId to be null").isNull();
                    assertThat(fetchedEntry.postings()).as("Expected 2 postings on journal entry").hasSize(2);

                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance debited from 10,000 to 7,000")
                            .isEqualTo(7_000L);
                    assertThat(client.getAccount(destination.id()).balanceMinor())
                            .as("Expected destination balance credited from 2,500 to 5,500")
                            .isEqualTo(5_500L);
                }
        );

        // 4. Idempotent replay
        StepLogger.step(
                "4. When replaying identical transfer with same Idempotency-Key -> Expect 201 + Idempotency-Replayed=true and no double-debit",
                () -> {
                    Response replayRaw = client.createTransferRaw(transferKey1, transfer1Req);
                    assertThat(replayRaw.statusCode()).as("Expected HTTP 201 on idempotent replay").isEqualTo(201);
                    assertThat(replayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER))
                            .as("Expected Idempotency-Replayed: true header")
                            .isEqualToIgnoringCase("true");
                    assertThat(replayRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();

                    TransferResponse replayBody = replayRaw.as(TransferResponse.class);
                    assertThat(replayBody.journalEntryId())
                            .as("Expected replayed journalEntryId to match original transfer")
                            .isEqualTo(transfer1.journalEntryId());
                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance unchanged at 7,000 after replay")
                            .isEqualTo(7_000L);
                    assertThat(client.getAccount(destination.id()).balanceMinor())
                            .as("Expected destination balance unchanged at 5,500 after replay")
                            .isEqualTo(5_500L);
                }
        );

        // 5. Altered payload with same Idempotency-Key -> 409 Conflict
        StepLogger.step(
                "5. When reusing Idempotency-Key with altered amount (3,500) -> Expect 409 Conflict with ProblemDetail.requestId",
                () -> {
                    CreateTransferRequest conflictingReq = LedgerDataFactory.transferWithEndToEndId(
                            transfer1Req.endToEndId(),
                            source.id(),
                            destination.id(),
                            3_500L,
                            "USD",
                            "Altered amount with reused key"
                    );
                    Response conflictRaw = client.createTransferRaw(transferKey1, conflictingReq);
                    assertThat(conflictRaw.statusCode())
                            .as("Expected HTTP 409 Conflict for idempotency payload mismatch")
                            .isEqualTo(409);
                    assertThat(conflictRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
                    ProblemDetailResponse conflictProblem = conflictRaw.as(ProblemDetailResponse.class);
                    assertThat(conflictProblem.requestId())
                            .as("Expected non-blank requestId in 409 ProblemDetail")
                            .isNotBlank();
                }
        );

        // 6. Second transfer & paginated newest-first statement
        StepLogger.step(
                "6. When posting a second 1,000 transfer -> Expect balances 6,000/6,500 and newest-first paginated statement",
                () -> {
                    CreateTransferRequest transfer2Req = LedgerDataFactory.transfer(
                            source.id(), destination.id(), 1_000L, "USD", "e2e-t2", "Second E2E transfer for statement ordering"
                    );
                    client.createTransfer(IdGenerator.idempotencyKey("xfer"), transfer2Req);
                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance 6,000 after second transfer")
                            .isEqualTo(6_000L);
                    assertThat(client.getAccount(destination.id()).balanceMinor())
                            .as("Expected destination balance 6,500 after second transfer")
                            .isEqualTo(6_500L);

                    PagedPostingsResponse statement = client.getAccountPostings(source.id(), 0, 10);
                    assertThat(statement.totalElements()).as("Expected at least 2 postings in statement").isGreaterThanOrEqualTo(2);
                    assertThat(statement.totalPages()).as("Expected at least 1 page").isGreaterThanOrEqualTo(1);
                    assertThat(statement.postings()).hasSizeGreaterThanOrEqualTo(2);
                    assertThat(statement.postings().get(0).amountMinor())
                            .as("Expected newest posting (1,000) to appear first")
                            .isEqualTo(1_000L);
                    assertThat(statement.postings().get(1).amountMinor())
                            .as("Expected earlier posting (3,000) to appear second")
                            .isEqualTo(3_000L);
                }
        );

        // 7. Compensating reversal of transfer 1
        String reversalKey = IdGenerator.idempotencyKey("rev");
        JournalEntryResponse reversalEntry = StepLogger.step(
                "7. When reversing transfer 1 -> Expect 201, balances restored to 9,000/3,500, and original marked REVERSED",
                () -> {
                    Response reversalRaw = client.reverseJournalEntryRaw(
                            transfer1.journalEntryId(),
                            reversalKey,
                            "Customer dispute refund"
                    );
                    assertThat(reversalRaw.statusCode()).as("Expected HTTP 201 Created for reversal").isEqualTo(201);
                    assertThat(reversalRaw.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();

                    JournalEntryResponse entry = reversalRaw.as(JournalEntryResponse.class);
                    assertThat(entry.id()).as("Expected non-null reversal entry ID").isNotNull();
                    assertThat(entry.reversedEntryId())
                            .as("Expected reversal.reversedEntryId to reference original journalEntryId")
                            .isEqualTo(transfer1.journalEntryId());

                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance restored from 6,000 to 9,000")
                            .isEqualTo(9_000L);
                    assertThat(client.getAccount(destination.id()).balanceMinor())
                            .as("Expected destination balance restored from 6,500 to 3,500")
                            .isEqualTo(3_500L);
                    assertThat(client.getJournalEntry(transfer1.journalEntryId()).status())
                            .as("Expected original journal entry to be marked REVERSED")
                            .isEqualTo("REVERSED");
                    return entry;
                }
        );

        // 8. Reversal idempotent replay
        StepLogger.step(
                "8. When replaying identical reversal -> Expect 201 + Idempotency-Replayed=true and balances unchanged",
                () -> {
                    Response reversalReplayRaw = client.reverseJournalEntryRaw(
                            transfer1.journalEntryId(),
                            reversalKey,
                            "Customer dispute refund"
                    );
                    assertThat(reversalReplayRaw.statusCode()).as("Expected HTTP 201 on reversal replay").isEqualTo(201);
                    assertThat(reversalReplayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER))
                            .as("Expected Idempotency-Replayed: true on reversal replay")
                            .isEqualToIgnoringCase("true");
                    JournalEntryResponse reversalReplay = reversalReplayRaw.as(JournalEntryResponse.class);
                    assertThat(reversalReplay.id())
                            .as("Expected replayed reversal ID to match original reversal")
                            .isEqualTo(reversalEntry.id());
                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance unchanged at 9,000 after reversal replay")
                            .isEqualTo(9_000L);
                }
        );

        // 9. Duplicate reversal with new key -> 409 Conflict
        StepLogger.step(
                "9. When reversing an already-reversed entry with a new key -> Expect 409 Conflict",
                () -> {
                    Response duplicateReversalRaw = client.reverseJournalEntryRaw(
                            transfer1.journalEntryId(),
                            IdGenerator.idempotencyKey("rev-dup"),
                            "Duplicate reversal attempt"
                    );
                    assertThat(duplicateReversalRaw.statusCode())
                            .as("Expected HTTP 409 Conflict for duplicate reversal")
                            .isEqualTo(409);
                }
        );

        // 10. Reverse-a-reversal -> 422 REVERSAL_NOT_ALLOWED
        StepLogger.step(
                "10. When attempting to reverse a reversal entry -> Expect 422 REVERSAL_NOT_ALLOWED",
                () -> {
                    Response reverseReversalRaw = client.reverseJournalEntryRaw(
                            reversalEntry.id(),
                            IdGenerator.idempotencyKey("rev-of-rev"),
                            "Cannot reverse a reversal"
                    );
                    assertThat(reverseReversalRaw.statusCode())
                            .as("Expected HTTP 422 Unprocessable Entity when reversing a reversal")
                            .isEqualTo(422);
                    ProblemDetailResponse problem = reverseReversalRaw.as(ProblemDetailResponse.class);
                    assertThat(problem.errorCode())
                            .as("Expected errorCode REVERSAL_NOT_ALLOWED")
                            .isEqualTo("REVERSAL_NOT_ALLOWED");
                    assertThat(problem.requestId()).as("Expected non-blank requestId").isNotBlank();
                }
        );

        // 11. Freeze source account -> 422 ACCOUNT_FROZEN
        StepLogger.step(
                "11. When source account is FROZEN -> Expect transfer rejected with 422 ACCOUNT_FROZEN",
                () -> {
                    AccountResponse frozen = client.updateAccountStatus(source.id(), "FROZEN");
                    assertThat(frozen.status()).as("Expected source account status FROZEN").isEqualTo("FROZEN");

                    CreateTransferRequest whileFrozenReq = LedgerDataFactory.transfer(
                            source.id(), destination.id(), 500L, "USD", "e2e-frz", "Should fail while frozen"
                    );
                    Response frozenTransferRaw = client.createTransferRaw(IdGenerator.idempotencyKey("xfer-frz"), whileFrozenReq);
                    assertThat(frozenTransferRaw.statusCode())
                            .as("Expected HTTP 422 when debiting frozen account")
                            .isEqualTo(422);
                    ProblemDetailResponse problem = frozenTransferRaw.as(ProblemDetailResponse.class);
                    assertThat(problem.errorCode())
                            .as("Expected errorCode ACCOUNT_FROZEN")
                            .isEqualTo("ACCOUNT_FROZEN");
                    assertThat(problem.requestId()).as("Expected non-blank requestId").isNotBlank();
                }
        );

        // 12. Unfreeze source account -> 201 POSTED
        StepLogger.step(
                "12. When source account is reactivated (ACTIVE) -> Expect 500 transfer to succeed (201) with final balances 8,500/4,000",
                () -> {
                    AccountResponse unfrozen = client.updateAccountStatus(source.id(), "ACTIVE");
                    assertThat(unfrozen.status()).as("Expected source account status ACTIVE").isEqualTo("ACTIVE");

                    CreateTransferRequest afterUnfreezeReq = LedgerDataFactory.transfer(
                            source.id(), destination.id(), 500L, "USD", "e2e-unfrz", "Succeeds after unfreeze"
                    );
                    TransferResponse afterUnfreeze = client.createTransfer(IdGenerator.idempotencyKey("xfer-unfrz"), afterUnfreezeReq);
                    assertThat(afterUnfreeze.status()).as("Expected transfer status POSTED after unfreeze").isEqualTo("POSTED");
                    assertThat(client.getAccount(source.id()).balanceMinor())
                            .as("Expected final source balance 8,500")
                            .isEqualTo(8_500L);
                    assertThat(client.getAccount(destination.id()).balanceMinor())
                            .as("Expected final destination balance 4,000")
                            .isEqualTo(4_000L);
                }
        );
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

        assertThat(debit.accountId()).as("Expected DEBIT posting on source account").isEqualTo(expectedDebitAccountId);
        assertThat(debit.amountMinor()).as("Expected DEBIT amount to match transfer").isEqualTo(expectedAmountMinor);
        assertThat(credit.accountId()).as("Expected CREDIT posting on destination account").isEqualTo(expectedCreditAccountId);
        assertThat(credit.amountMinor()).as("Expected CREDIT amount to match transfer").isEqualTo(expectedAmountMinor);
    }
}
