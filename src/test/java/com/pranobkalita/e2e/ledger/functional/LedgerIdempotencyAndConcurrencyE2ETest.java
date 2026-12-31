package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Idempotency & Concurrency")
@DisplayName("Idempotency & Concurrency E2E (S10-S12)")
class LedgerIdempotencyAndConcurrencyE2ETest extends BaseE2ETest {

    private final LedgerApiClient rootClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("S10 — Exact Idempotent Replay (201 + Idempotency-Replayed: true)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S10 — Re-sending identical Idempotency-Key and body returns 201 + Idempotency-Replayed: true without double-debit")
    @Description("When re-sending an identical Idempotency-Key and identical JSON body, "
            + "then the API returns 201 Created with header Idempotency-Replayed=true, identical journalEntryId, and debits balances only once.")
    void s10_exactIdempotentReplay201() {
        StepLogger.param("transferAmountMinor", 2_000L);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s10", "S10 User");
        AccountResponse source = user.createAccount("USD", 10_000L, "s10-src");
        AccountResponse dest = user.createAccount("USD", 1_000L, "s10-dst");

        String idemKey = IdGenerator.idempotencyKey("s10-replay");
        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), dest.id(), 2_000L, "USD", "s10-rep", "S10 idempotent transfer"
        );

        TransferResponse first = StepLogger.step(
                "When initial POST /v1/transfers is executed -> Expect 201 Created",
                () -> user.createTransfer(idemKey, req)
        );

        StepLogger.step("When identical key + payload is replayed -> Expect 201 + Idempotency-Replayed: true and single debit", () -> {
            Response replayRaw = user.createTransferRaw(idemKey, req);
            assertThat(replayRaw.statusCode()).as("Expected HTTP 201 Created on idempotent replay").isEqualTo(201);
            assertThat(replayRaw.header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER))
                    .as("Expected Idempotency-Replayed: true header")
                    .isEqualToIgnoringCase("true");

            TransferResponse replayBody = replayRaw.as(TransferResponse.class);
            assertThat(replayBody.journalEntryId())
                    .as("Expected replayed journalEntryId to match original transfer")
                    .isEqualTo(first.journalEntryId());

            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source debited only once (10,000 -> 8,000)")
                    .isEqualTo(8_000L);
            assertThat(user.getAccount(dest.id()).balanceMinor())
                    .as("Expected destination credited only once (1,000 -> 3,000)")
                    .isEqualTo(3_000L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S11 — Idempotency Key Reuse with Altered Payload (409 Conflict)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S11 — Re-sending same Idempotency-Key with altered amountMinor returns 409 Conflict and leaves balances untouched")
    @Description("When re-sending the same Idempotency-Key with a different amountMinor, "
            + "then the API returns 409 Conflict with title='Conflict' and leaves account balances untouched.")
    void s11_idempotencyKeyReuseWithAlteredPayload409() {
        StepLogger.param("originalAmountMinor", 1_500L);
        StepLogger.param("alteredAmountMinor", 2_500L);
        StepLogger.param("expectedStatus", 409);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s11", "S11 User");
        AccountResponse source = user.createAccount("USD", 10_000L, "s11-src");
        AccountResponse dest = user.createAccount("USD", 0L, "s11-dst");

        String idemKey = IdGenerator.idempotencyKey("s11-conflict");
        CreateTransferRequest originalReq = LedgerDataFactory.transfer(
                source.id(), dest.id(), 1_500L, "USD", "s11-orig", "Original transfer"
        );

        StepLogger.step("Given initial 1,500 transfer is posted with Idempotency-Key",
                () -> user.createTransfer(idemKey, originalReq));

        StepLogger.step("When reusing the same Idempotency-Key with amountMinor=2,500 -> Expect 409 Conflict and untouched balances", () -> {
            CreateTransferRequest alteredReq = LedgerDataFactory.transferWithEndToEndId(
                    originalReq.endToEndId(), source.id(), dest.id(), 2_500L, "USD", "Altered amount"
            );
            Response conflictRaw = user.createTransferRaw(idemKey, alteredReq);
            assertThat(conflictRaw.statusCode())
                    .as("Expected HTTP 409 Conflict when reusing Idempotency-Key with altered payload")
                    .isEqualTo(409);
            ProblemDetailResponse problem = conflictRaw.as(ProblemDetailResponse.class);
            assertThat(problem.title())
                    .as("Expected RFC 7807 ProblemDetail title='Conflict'")
                    .isEqualTo("Conflict");
            assertThat(problem.requestId()).as("Expected non-blank requestId").isNotBlank();

            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source balance untouched at 8,500")
                    .isEqualTo(8_500L);
            assertThat(user.getAccount(dest.id()).balanceMinor())
                    .as("Expected destination balance untouched at 1,500")
                    .isEqualTo(1_500L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("S12 — Simultaneous Identical-Key Race (5 Concurrent Threads)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S12 — 5 concurrent threads sending the exact same brand-new Idempotency-Key all return 201 with same journalEntryId and single debit")
    @Description("When 5 parallel requests simultaneously send the exact same brand-new Idempotency-Key and payload, "
            + "then all 5 return HTTP 201 with the exact same journalEntryId, zero 409/500 errors, and the source account is debited only once.")
    void s12_simultaneousIdenticalKeyRace5ConcurrentThreads() throws Exception {
        int threads = 5;
        long transferAmount = 1_000L;
        StepLogger.param("concurrentThreads", threads);
        StepLogger.param("transferAmountMinor", transferAmount);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s12", "S12 User");
        AccountResponse source = user.createAccount("USD", 10_000L, "s12-src");
        AccountResponse dest = user.createAccount("USD", 0L, "s12-dst");

        String sharedKey = IdGenerator.idempotencyKey("s12-race");
        CreateTransferRequest sharedReq = LedgerDataFactory.transfer(
                source.id(), dest.id(), transferAmount, "USD", "s12-race", "Concurrent identical-key transfer"
        );

        List<Response> responses = StepLogger.step(
                "When 5 parallel threads fire POST /v1/transfers simultaneously with the exact same Idempotency-Key",
                () -> {
                    ExecutorService pool = Executors.newFixedThreadPool(threads);
                    CountDownLatch ready = new CountDownLatch(threads);
                    CountDownLatch go = new CountDownLatch(1);
                    List<Future<Response>> futures = new ArrayList<>();
                    try {
                        for (int i = 0; i < threads; i++) {
                            Callable<Response> task = () -> {
                                ready.countDown();
                                go.await(5, TimeUnit.SECONDS);
                                return user.createTransferRaw(sharedKey, sharedReq);
                            };
                            futures.add(pool.submit(task));
                        }
                        assertThat(ready.await(5, TimeUnit.SECONDS))
                                .as("Expected all 5 worker threads to reach the start barrier")
                                .isTrue();
                        go.countDown();

                        List<Response> collected = new ArrayList<>(threads);
                        for (Future<Response> f : futures) {
                            collected.add(f.get(15, TimeUnit.SECONDS));
                        }
                        return collected;
                    } finally {
                        pool.shutdownNow();
                    }
                }
        );

        StepLogger.step("Then all 5 return 201 with the exact same journalEntryId, zero 409/500, and debited only once", () -> {
            List<Integer> statusCodes = responses.stream().map(Response::statusCode).toList();
            assertThat(statusCodes)
                    .as("Expected all 5 concurrent responses to be HTTP 201 (zero 409/500)")
                    .containsExactly(201, 201, 201, 201, 201);

            Set<UUID> uniqueJournalIds = responses.stream()
                    .map(r -> r.as(TransferResponse.class).journalEntryId())
                    .collect(Collectors.toSet());
            assertThat(uniqueJournalIds)
                    .as("Expected all 5 concurrent responses to return the exact same journalEntryId")
                    .hasSize(1);

            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source account debited only once (10,000 -> 9,000)")
                    .isEqualTo(9_000L);
            assertThat(user.getAccount(dest.id()).balanceMinor())
                    .as("Expected destination account credited only once (0 -> 1,000)")
                    .isEqualTo(1_000L);
        });
    }
}
