package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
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
@Feature("Transfer Business Rules & Validation")
@DisplayName("Transfer Business Rules E2E (S04-S09)")
class LedgerTransferRulesE2ETest extends BaseE2ETest {

    private final LedgerApiClient rootClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("S04 — Same-Currency Happy Path (201)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S04 — Same-currency GBP transfer returns 201 POSTED with balanced DEBIT/CREDIT postings and updated balances")
    @Description("Given source (GBP, 100000) and dest (GBP, 0) owned by the authenticated user, "
            + "when POST /v1/transfers (amountMinor=2500, currency=GBP, unique Idempotency-Key), "
            + "then API returns 201 Created, status=POSTED, 2 postings (DEBIT 2500 + CREDIT 2500), and balances update to 97500 and 2500.")
    void s04_sameCurrencyHappyPath201() {
        StepLogger.param("currency", "GBP");
        StepLogger.param("sourceInitialBalanceMinor", 100_000L);
        StepLogger.param("destInitialBalanceMinor", 0L);
        StepLogger.param("transferAmountMinor", 2_500L);

        LedgerApiClient user = rootClient.registerAndAuthenticate("s04", "S04 User");

        AccountResponse source = StepLogger.step(
                "Given GBP source account with balance 100,000",
                () -> user.createAccount("GBP", 100_000L, "s04-src")
        );
        AccountResponse dest = StepLogger.step(
                "Given GBP destination account with balance 0",
                () -> user.createAccount("GBP", 0L, "s04-dst")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), dest.id(), 2_500L, "GBP", "s04-gbp", "S04 GBP happy path transfer"
        );

        Response response = StepLogger.step(
                "When POST /v1/transfers posts 2,500 GBP with unique Idempotency-Key",
                () -> user.createTransferRaw(IdGenerator.idempotencyKey("s04"), req)
        );

        StepLogger.step("Then 201 POSTED with balanced DEBIT/CREDIT postings and balances 97,500 / 2,500", () -> {
            assertThat(response.statusCode()).as("Expected HTTP 201 Created for valid GBP transfer").isEqualTo(201);
            TransferResponse body = response.as(TransferResponse.class);
            assertThat(body.journalEntryId()).as("Expected non-null journalEntryId").isNotNull();
            assertThat(body.status()).as("Expected transfer status=POSTED").isEqualTo("POSTED");
            assertThat(body.postings()).as("Expected 2 double-entry postings").hasSize(2);
            assertBalancedPostings(body.postings(), source.id(), dest.id(), 2_500L);

            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source balance debited from 100,000 to 97,500")
                    .isEqualTo(97_500L);
            assertThat(user.getAccount(dest.id()).balanceMinor())
                    .as("Expected destination balance credited from 0 to 2,500")
                    .isEqualTo(2_500L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S05 — Currency Mismatch (422 CURRENCY_MISMATCH)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("S05 — Cross-currency GBP -> USD transfer returns 422 CURRENCY_MISMATCH and leaves balances unchanged")
    @Description("Given source (GBP, 100000) and dest (USD, 100000), when POST /v1/transfers (currency=GBP, amountMinor=2500), "
            + "then API returns 422 Unprocessable Entity with errorCode='CURRENCY_MISMATCH' and both balances remain 100000.")
    void s05_currencyMismatch422() {
        StepLogger.param("sourceCurrency", "GBP");
        StepLogger.param("destCurrency", "USD");
        StepLogger.param("expectedErrorCode", "CURRENCY_MISMATCH");

        LedgerApiClient user = rootClient.registerAndAuthenticate("s05", "S05 User");

        AccountResponse gbpSource = StepLogger.step(
                "Given GBP source account with balance 100,000",
                () -> user.createAccount("GBP", 100_000L, "s05-gbp")
        );
        AccountResponse usdDest = StepLogger.step(
                "Given USD destination account with balance 100,000",
                () -> user.createAccount("USD", 100_000L, "s05-usd")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                gbpSource.id(), usdDest.id(), 2_500L, "GBP", "s05-ccy", "Cross-currency GBP to USD attempt"
        );

        Response response = StepLogger.step(
                "When POST /v1/transfers attempts GBP -> USD transfer",
                () -> user.createTransferRaw(IdGenerator.idempotencyKey("s05"), req)
        );

        StepLogger.step("Then 422 CURRENCY_MISMATCH is returned and both balances remain 100,000", () -> {
            assertProblem(response, 422, "CURRENCY_MISMATCH");
            assertThat(user.getAccount(gbpSource.id()).balanceMinor())
                    .as("Expected GBP source balance unchanged at 100,000")
                    .isEqualTo(100_000L);
            assertThat(user.getAccount(usdDest.id()).balanceMinor())
                    .as("Expected USD destination balance unchanged at 100,000")
                    .isEqualTo(100_000L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S06 — Same Account Self-Transfer (422 SAME_ACCOUNT_TRANSFER)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("S06 — Transfer with source == destination returns 422 SAME_ACCOUNT_TRANSFER")
    @Description("Given accountA (USD, 10000), when POST /v1/transfers with sourceAccountId == destinationAccountId == accountA, "
            + "then API returns 422 Unprocessable Entity with errorCode='SAME_ACCOUNT_TRANSFER'.")
    void s06_sameAccountSelfTransfer422() {
        StepLogger.param("expectedErrorCode", "SAME_ACCOUNT_TRANSFER");

        LedgerApiClient user = rootClient.registerAndAuthenticate("s06", "S06 User");
        AccountResponse accountA = StepLogger.step(
                "Given accountA (USD, 10,000)",
                () -> user.createAccount("USD", 10_000L, "s06-same")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                accountA.id(), accountA.id(), 1_000L, "USD", "s06-self", "Self-transfer attempt"
        );

        Response response = StepLogger.step(
                "When POST /v1/transfers has sourceAccountId == destinationAccountId == accountA",
                () -> user.createTransferRaw(IdGenerator.idempotencyKey("s06"), req)
        );

        StepLogger.step("Then 422 SAME_ACCOUNT_TRANSFER is returned",
                () -> assertProblem(response, 422, "SAME_ACCOUNT_TRANSFER"));
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S07 — Frozen Account Guard & Unfreeze Recovery")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S07 — Frozen source returns 422 ACCOUNT_FROZEN; unfreezing to ACTIVE allows retry to succeed (201)")
    @Description("Given source frozen via PATCH /v1/accounts/{id}/status (FROZEN), when POST /v1/transfers from source -> dest, "
            + "then API returns 422 with errorCode='ACCOUNT_FROZEN'. Follow-up: PATCH back to ACTIVE and retry with a new Idempotency-Key -> 201 Created.")
    void s07_frozenAccountBlocked422AndUnfreezeRecovers201() {
        StepLogger.param("expectedFrozenErrorCode", "ACCOUNT_FROZEN");

        LedgerApiClient user = rootClient.registerAndAuthenticate("s07", "S07 User");

        AccountResponse source = StepLogger.step(
                "Given funded USD source account (10,000) and destination account (0)",
                () -> user.createAccount("USD", 10_000L, "s07-src")
        );
        AccountResponse dest = user.createAccount("USD", 0L, "s07-dst");

        StepLogger.step("When source account is frozen via PATCH /v1/accounts/{id}/status -> FROZEN", () -> {
            AccountResponse frozen = user.updateAccountStatus(source.id(), "FROZEN");
            assertThat(frozen.status()).as("Expected source account status=FROZEN").isEqualTo("FROZEN");
        });

        StepLogger.step("Then POST /v1/transfers from frozen source returns 422 ACCOUNT_FROZEN", () -> {
            CreateTransferRequest req = LedgerDataFactory.transfer(
                    source.id(), dest.id(), 1_000L, "USD", "s07-frz", "Transfer while frozen"
            );
            Response res = user.createTransferRaw(IdGenerator.idempotencyKey("s07-frz"), req);
            assertProblem(res, 422, "ACCOUNT_FROZEN");
        });

        StepLogger.step("Follow-up: When source is unfrozen to ACTIVE and transfer retried with new key -> Expect 201 Created", () -> {
            AccountResponse active = user.updateAccountStatus(source.id(), "ACTIVE");
            assertThat(active.status()).as("Expected source account status=ACTIVE").isEqualTo("ACTIVE");

            CreateTransferRequest retryReq = LedgerDataFactory.transfer(
                    source.id(), dest.id(), 1_000L, "USD", "s07-act", "Transfer after unfreeze"
            );
            Response retryRes = user.createTransferRaw(IdGenerator.idempotencyKey("s07-act"), retryReq);
            assertThat(retryRes.statusCode()).as("Expected HTTP 201 Created after unfreezing source").isEqualTo(201);
            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source balance debited to 9,000")
                    .isEqualTo(9_000L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S08 — Insufficient Funds / Overdraft (422 INSUFFICIENT_FUNDS)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("S08 — Transfer exceeding balance (501 > 500) returns 422 INSUFFICIENT_FUNDS and balance stays 500")
    @Description("Given source (USD, 500) and dest (USD, 0), when POST /v1/transfers (amountMinor=501), "
            + "then API returns 422 Unprocessable Entity with errorCode='INSUFFICIENT_FUNDS' and source balance stays 500.")
    void s08_insufficientFunds422() {
        StepLogger.param("sourceBalanceMinor", 500L);
        StepLogger.param("transferAmountMinor", 501L);
        StepLogger.param("expectedErrorCode", "INSUFFICIENT_FUNDS");

        LedgerApiClient user = rootClient.registerAndAuthenticate("s08", "S08 User");
        AccountResponse source = StepLogger.step(
                "Given source (USD, 500) and dest (USD, 0)",
                () -> user.createAccount("USD", 500L, "s08-src")
        );
        AccountResponse dest = user.createAccount("USD", 0L, "s08-dst");

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), dest.id(), 501L, "USD", "s08-od", "Overdraft by 1 minor unit"
        );

        Response response = StepLogger.step(
                "When POST /v1/transfers attempts 501 USD from 500 USD account",
                () -> user.createTransferRaw(IdGenerator.idempotencyKey("s08"), req)
        );

        StepLogger.step("Then 422 INSUFFICIENT_FUNDS is returned and balance stays 500", () -> {
            assertProblem(response, 422, "INSUFFICIENT_FUNDS");
            assertThat(user.getAccount(source.id()).balanceMinor())
                    .as("Expected source balance unchanged at 500")
                    .isEqualTo(500L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S09 — Missing Header (400) & Unknown Resource (404)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("S09 — Missing Idempotency-Key returns 400; unknown account GET or transfer returns 404")
    @Description("When POST /v1/transfers omits Idempotency-Key -> 400 Bad Request. "
            + "When GET /v1/accounts/{randomUuid} or POST /v1/transfers with nonexistent UUID -> 404 Not Found.")
    void s09_missingIdempotencyHeader400AndUnknownResource404() {
        LedgerApiClient user = rootClient.registerAndAuthenticate("s09", "S09 User");
        AccountResponse source = user.createAccount("USD", 5_000L, "s09-src");
        AccountResponse dest = user.createAccount("USD", 0L, "s09-dst");

        StepLogger.step("When POST /v1/transfers omits Idempotency-Key -> Expect 400 Bad Request", () -> {
            CreateTransferRequest req = LedgerDataFactory.transfer(
                    source.id(), dest.id(), 100L, "USD", "s09-nokey", "Missing Idempotency-Key"
            );
            Response res = user.createTransferRaw(null, req);
            assertThat(res.statusCode())
                    .as("Expected HTTP 400 Bad Request when Idempotency-Key header is missing")
                    .isEqualTo(400);
            assertThat(res.as(ProblemDetailResponse.class).requestId())
                    .as("Expected non-blank ProblemDetail.requestId on 400 response")
                    .isNotBlank();
        });

        StepLogger.step("When GET /v1/accounts/{randomUuid} -> Expect 404 Not Found", () -> {
            Response res = user.getAccountRaw(UUID.randomUUID());
            assertThat(res.statusCode())
                    .as("Expected HTTP 404 Not Found for unknown account UUID")
                    .isEqualTo(404);
            assertThat(res.as(ProblemDetailResponse.class).requestId())
                    .as("Expected non-blank ProblemDetail.requestId on 404 account lookup")
                    .isNotBlank();
        });

        StepLogger.step("When POST /v1/transfers references nonexistent destination UUID -> Expect 404 Not Found", () -> {
            CreateTransferRequest unknownDestReq = LedgerDataFactory.transfer(
                    source.id(), UUID.randomUUID(), 100L, "USD", "s09-404", "Nonexistent destination account"
            );
            Response res = user.createTransferRaw(IdGenerator.idempotencyKey("s09-404"), unknownDestReq);
            assertThat(res.statusCode())
                    .as("Expected HTTP 404 Not Found when transfer references nonexistent account UUID")
                    .isEqualTo(404);
            assertThat(res.as(ProblemDetailResponse.class).requestId())
                    .as("Expected non-blank ProblemDetail.requestId on 404 transfer")
                    .isNotBlank();
        });
    }

    private static void assertProblem(Response response, int expectedStatus, String expectedErrorCode) {
        assertThat(response.statusCode())
                .as("Expected HTTP %d for errorCode=%s", expectedStatus, expectedErrorCode)
                .isEqualTo(expectedStatus);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                .as("Expected non-blank X-Request-Id header")
                .isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.errorCode())
                .as("Expected ProblemDetail.errorCode=%s", expectedErrorCode)
                .isEqualTo(expectedErrorCode);
        assertThat(problem.requestId())
                .as("Expected non-blank ProblemDetail.requestId")
                .isNotBlank();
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
        assertThat(debit.amountMinor()).as("Expected DEBIT amount to equal transfer amount").isEqualTo(expectedAmountMinor);
        assertThat(credit.accountId()).as("Expected CREDIT posting on destination account").isEqualTo(expectedCreditAccountId);
        assertThat(credit.amountMinor()).as("Expected CREDIT amount to equal transfer amount").isEqualTo(expectedAmountMinor);
    }
}
