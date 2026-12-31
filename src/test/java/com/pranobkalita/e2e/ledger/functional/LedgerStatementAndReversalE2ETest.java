package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.JournalEntryResponse;
import com.pranobkalita.e2e.ledger.model.response.PagedPostingsResponse;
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

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Account Statements & Compensating Reversals")
@DisplayName("Statement & Compensating Reversal E2E (S13-S14)")
class LedgerStatementAndReversalE2ETest extends BaseE2ETest {

    private final LedgerApiClient rootClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("S13 — Paginated Account Statement (200, Newest-First)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("S13 — GET /v1/accounts/{source}/postings?page=0&size=1 returns totalElements=2, totalPages=2, newest posting first")
    @Description("Given 2 transfers posted from source (first 1,000 then 2,500), when GET /v1/accounts/{source}/postings?page=0&size=1, "
            + "then API returns 200 OK with totalElements=2, totalPages=2, and the newest posting (2,500) returned first.")
    void s13_paginatedStatementNewestFirst200() {
        StepLogger.param("page", 0);
        StepLogger.param("size", 1);
        StepLogger.param("expectedTotalElements", 2);
        StepLogger.param("expectedTotalPages", 2);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s13", "S13 User");
        AccountResponse source = user.createAccount("USD", 10_000L, "s13-src");
        AccountResponse dest = user.createAccount("USD", 0L, "s13-dst");

        StepLogger.step("Given 2 transfers (1,000 then 2,500) are posted from source", () -> {
            user.createTransfer(
                    IdGenerator.idempotencyKey("s13-t1"),
                    LedgerDataFactory.transfer(source.id(), dest.id(), 1_000L, "USD", "s13-t1", "Older transfer")
            );
            user.createTransfer(
                    IdGenerator.idempotencyKey("s13-t2"),
                    LedgerDataFactory.transfer(source.id(), dest.id(), 2_500L, "USD", "s13-t2", "Newer transfer")
            );
        });

        PagedPostingsResponse page0 = StepLogger.step(
                "When GET /v1/accounts/{source}/postings?page=0&size=1 is requested",
                () -> user.getAccountPostings(source.id(), 0, 1)
        );

        StepLogger.step("Then 200 OK returns totalElements=2, totalPages=2, and newest posting (2,500) first", () -> {
            assertThat(page0.totalElements()).as("Expected totalElements=2").isEqualTo(2L);
            assertThat(page0.totalPages()).as("Expected totalPages=2 when size=1").isEqualTo(2);
            assertThat(page0.postings()).as("Expected 1 posting on page 0").hasSize(1);
            assertThat(page0.postings().get(0).amountMinor())
                    .as("Expected newest posting (2,500) to be returned first")
                    .isEqualTo(2_500L);
        });
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("S14 — Compensating Reversal, Replay, Duplicate & Reverse-of-Reversal Guards")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S14 — Reversal (201), replay (201 + Idempotency-Replayed: true), duplicate reversal (409), reverse-a-reversal (422 REVERSAL_NOT_ALLOWED)")
    @Description("When POST /v1/journal-entries/{origId}/reverse with key rev-1 -> 201 Created, reversedEntryId=origId, balances restored, "
            + "and GET /v1/journal-entries/{origId} shows status=REVERSED. Replaying rev-1 returns 201 + Idempotency-Replayed=true. "
            + "Duplicate reversal with new key rev-2 returns 409 Conflict. Reversing the reversal returns 422 REVERSAL_NOT_ALLOWED.")
    void s14_compensatingReversalAndGuards() {
        StepLogger.param("transferAmountMinor", 3_000L);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s14", "S14 User");
        AccountResponse source = user.createAccount("USD", 10_000L, "s14-src");
        AccountResponse dest = user.createAccount("USD", 2_000L, "s14-dst");

        TransferResponse original = StepLogger.step(
                "Given an original 3,000 USD transfer is posted (balances 7,000 / 5,000)",
                () -> user.createTransfer(
                        IdGenerator.idempotencyKey("s14-orig"),
                        LedgerDataFactory.transfer(source.id(), dest.id(), 3_000L, "USD", "s14-orig", "Original transfer")
                )
        );

        String revKey1 = IdGenerator.idempotencyKey("rev-1");
        JournalEntryResponse reversal = StepLogger.step(
                "When POST /v1/journal-entries/{origId}/reverse with rev-1 -> Expect 201, reversedEntryId=origId, balances restored, original=REVERSED",
                () -> {
                    Response raw = user.reverseJournalEntryRaw(original.journalEntryId(), revKey1, "Dispute refund");
                    assertThat(raw.statusCode()).as("Expected HTTP 201 Created for compensating reversal").isEqualTo(201);

                    JournalEntryResponse entry = raw.as(JournalEntryResponse.class);
                    assertThat(entry.id()).as("Expected non-null reversal entry ID").isNotNull();
                    assertThat(entry.reversedEntryId())
                            .as("Expected reversedEntryId to match original journalEntryId")
                            .isEqualTo(original.journalEntryId());

                    assertThat(user.getAccount(source.id()).balanceMinor())
                            .as("Expected source balance restored to 10,000")
                            .isEqualTo(10_000L);
                    assertThat(user.getAccount(dest.id()).balanceMinor())
                            .as("Expected destination balance restored to 2,000")
                            .isEqualTo(2_000L);
                    assertThat(user.getJournalEntry(original.journalEntryId()).status())
                            .as("Expected original journal entry status=REVERSED")
                            .isEqualTo("REVERSED");
                    return entry;
                }
        );

        StepLogger.step(
                "When replaying identical rev-1 -> Expect 201 + Idempotency-Replayed: true and balances unchanged",
                () -> {
                    Response replayRaw = user.reverseJournalEntryRaw(original.journalEntryId(), revKey1, "Dispute refund");
                    assertThat(replayRaw.statusCode()).as("Expected HTTP 201 on reversal replay").isEqualTo(201);
                    assertThat(replayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER))
                            .as("Expected Idempotency-Replayed: true header")
                            .isEqualToIgnoringCase("true");
                    assertThat(replayRaw.as(JournalEntryResponse.class).id())
                            .as("Expected replayed reversal ID to match original reversal")
                            .isEqualTo(reversal.id());
                }
        );

        StepLogger.step(
                "When attempting duplicate reversal with new key rev-2 -> Expect 409 Conflict",
                () -> {
                    Response dupRaw = user.reverseJournalEntryRaw(
                            original.journalEntryId(),
                            IdGenerator.idempotencyKey("rev-2"),
                            "Duplicate reversal"
                    );
                    assertThat(dupRaw.statusCode())
                            .as("Expected HTTP 409 Conflict for duplicate reversal with new key")
                            .isEqualTo(409);
                }
        );

        StepLogger.step(
                "When attempting to reverse the reversal entry -> Expect 422 REVERSAL_NOT_ALLOWED",
                () -> {
                    Response revOfRevRaw = user.reverseJournalEntryRaw(
                            reversal.id(),
                            IdGenerator.idempotencyKey("rev-of-rev"),
                            "Reverse a reversal"
                    );
                    assertThat(revOfRevRaw.statusCode())
                            .as("Expected HTTP 422 Unprocessable Entity when reversing a reversal")
                            .isEqualTo(422);
                    ProblemDetailResponse problem = revOfRevRaw.as(ProblemDetailResponse.class);
                    assertThat(problem.errorCode())
                            .as("Expected errorCode=REVERSAL_NOT_ALLOWED")
                            .isEqualTo("REVERSAL_NOT_ALLOWED");
                    assertThat(problem.requestId()).as("Expected non-blank requestId").isNotBlank();
                }
        );
    }
}
