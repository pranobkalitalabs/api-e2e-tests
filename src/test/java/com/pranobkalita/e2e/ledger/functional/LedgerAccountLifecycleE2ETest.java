package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.PagedPostingsResponse;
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

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Account Lifecycle (v1.2)")
@DisplayName("Account Lifecycle E2E (E2E-ACC-01..08)")
class LedgerAccountLifecycleE2ETest extends BaseE2ETest {

    private final LedgerApiClient rootClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("E2E-ACC-01 — Multi-Currency Account Creation (USD, GBP, JPY, KWD)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("E2E-ACC-01 — Create accounts across 2-decimal (USD/GBP), 0-decimal (JPY), and 3-decimal (KWD) currencies")
    @Description("Given an authenticated user, when creating USD (100000), GBP (50000), JPY (1000), and KWD (10500) accounts, "
            + "then each returns 201 Created with exact currency, balanceMinor, and status=ACTIVE.")
    void e2eAcc01_createAccountsAcrossCurrencies() {
        StepLogger.param("currencies", "USD=100000, GBP=50000, JPY=1000, KWD=10500");
        LedgerApiClient user = rootClient.registerAndAuthenticate("acc01", "ACC01 User");

        StepLogger.step("When creating USD, GBP, JPY (0-decimal), and KWD (3-decimal) accounts -> Expect 201 with exact minor units", () -> {
            AccountResponse usd = user.createAccount("USD", 100_000L, "acc01-usd");
            AccountResponse gbp = user.createAccount("GBP", 50_000L, "acc01-gbp");
            AccountResponse jpy = user.createAccount("JPY", 1_000L, "acc01-jpy");
            AccountResponse kwd = user.createAccount("KWD", 10_500L, "acc01-kwd");

            assertThat(usd.currency()).as("Expected USD currency").isEqualTo("USD");
            assertThat(usd.balanceMinor()).as("Expected USD balance 100000").isEqualTo(100_000L);
            assertThat(gbp.currency()).as("Expected GBP currency").isEqualTo("GBP");
            assertThat(gbp.balanceMinor()).as("Expected GBP balance 50000").isEqualTo(50_000L);
            assertThat(jpy.currency()).as("Expected JPY currency").isEqualTo("JPY");
            assertThat(jpy.balanceMinor()).as("Expected JPY balance 1000").isEqualTo(1_000L);
            assertThat(kwd.currency()).as("Expected KWD currency").isEqualTo("KWD");
            assertThat(kwd.balanceMinor()).as("Expected KWD balance 10500").isEqualTo(10_500L);
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("E2E-ACC-02 — Duplicate externalRef Rejected on Create (409)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("E2E-ACC-02 — Creating a second account with duplicate externalRef returns 409 Conflict")
    @Description("Given an existing account with externalRef X, when creating a second account with the exact same externalRef X, "
            + "then the API rejects it with HTTP 409 Conflict (RFC 7807 ProblemDetail).")
    void e2eAcc02_duplicateExternalRefRejected409() {
        String sharedRef = IdGenerator.externalRef("acc02-dup");
        StepLogger.param("externalRef", sharedRef);
        StepLogger.param("expectedStatus", 409);

        LedgerApiClient user = rootClient.registerAndAuthenticate("acc02", "ACC02 User");
        CreateAccountRequest req = new CreateAccountRequest("USD", 1_000L, sharedRef);

        StepLogger.step("Given first account is created with externalRef", () -> {
            Response first = user.createAccountRaw(req);
            assertThat(first.statusCode()).as("Expected HTTP 201 for first account").isEqualTo(201);
        });

        StepLogger.step("When creating a second account with the same externalRef -> Expect 409 Conflict", () -> {
            Response dup = user.createAccountRaw(req);
            assertThat(dup.statusCode())
                    .as("Expected HTTP 409 Conflict for duplicate externalRef")
                    .isEqualTo(409);
            assertThat(dup.as(ProblemDetailResponse.class).requestId())
                    .as("Expected non-blank ProblemDetail.requestId on 409")
                    .isNotBlank();
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("E2E-ACC-03 & E2E-ACC-04 — Rename Account (200) & Duplicate Rename Rejected (409)")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("E2E-ACC-03/04 — PATCH /v1/accounts/{id} renames externalRef (200) and rejects duplicate externalRef (409)")
    @Description("Given Account A and Account B owned by the user, when renaming Account A via PATCH /v1/accounts/{id} with a unique externalRef, "
            + "then API returns 200 OK and persists the new externalRef. When renaming Account B to Account A's externalRef, "
            + "then API returns 409 Conflict and Account B's externalRef remains unchanged.")
    void e2eAcc03And04_renameAccountAndRejectDuplicate409() {
        LedgerApiClient user = rootClient.registerAndAuthenticate("acc03", "ACC03 User");
        AccountResponse accountA = user.createAccount("USD", 1_000L, "acc03-a");
        AccountResponse accountB = user.createAccount("USD", 2_000L, "acc03-b");
        String newUniqueName = IdGenerator.externalRef("acc03-renamed");

        StepLogger.step("When renaming Account A to a unique externalRef -> Expect 200 OK and persisted change", () -> {
            AccountResponse renamed = user.renameAccount(accountA.id(), newUniqueName);
            assertThat(renamed.externalRef())
                    .as("Expected PATCH response to carry updated externalRef")
                    .isEqualTo(newUniqueName);
            assertThat(user.getAccount(accountA.id()).externalRef())
                    .as("Expected subsequent GET to persist updated externalRef")
                    .isEqualTo(newUniqueName);
        });

        StepLogger.step("When renaming Account B to Account A's existing externalRef -> Expect 409 Conflict and B unchanged", () -> {
            Response dupRename = user.renameAccountRaw(accountB.id(), newUniqueName);
            assertThat(dupRename.statusCode())
                    .as("Expected HTTP 409 Conflict when renaming to a duplicate externalRef")
                    .isEqualTo(409);
            assertThat(dupRename.as(ProblemDetailResponse.class).requestId())
                    .as("Expected non-blank ProblemDetail.requestId")
                    .isNotBlank();
            assertThat(user.getAccount(accountB.id()).externalRef())
                    .as("Expected Account B externalRef to remain unchanged after failed rename")
                    .isEqualTo(accountB.externalRef());
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("E2E-ACC-06 — Soft-Close Blocked on Non-Zero Balance (422 NON_ZERO_BALANCE)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("E2E-ACC-06 — DELETE /v1/accounts/{id} on funded account returns 422 NON_ZERO_BALANCE")
    @Description("Given a funded account (balanceMinor=5000), when DELETE /v1/accounts/{id} is called, "
            + "then the API rejects soft-close with HTTP 422 (errorCode='NON_ZERO_BALANCE') and account remains ACTIVE.")
    void e2eAcc06_softCloseBlockedOnNonZeroBalance422() {
        StepLogger.param("expectedErrorCode", "NON_ZERO_BALANCE");

        LedgerApiClient user = rootClient.registerAndAuthenticate("acc06", "ACC06 User");
        AccountResponse funded = user.createAccount("USD", 5_000L, "acc06-funded");

        StepLogger.step("When DELETE /v1/accounts/{id} is called on funded account -> Expect 422 NON_ZERO_BALANCE", () -> {
            Response res = user.closeAccountRaw(funded.id());
            assertProblem(res, 422, "NON_ZERO_BALANCE");
            assertThat(user.getAccount(funded.id()).status())
                    .as("Expected funded account to remain ACTIVE after rejected close")
                    .isEqualTo("ACTIVE");
        });
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("E2E-ACC-07 & E2E-ACC-08 — Soft-Close Zero-Balance Account, Visibility, Statement Audit & Mutation Guards")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("E2E-ACC-07/08 — Soft-close sets CLOSED+closedAt, filters listAccounts, preserves postings, and blocks mutations (422/409)")
    @Description("Given an account with postings zeroed out to 0 balance, when DELETE /v1/accounts/{id} is called, "
            + "then API returns 200 OK with status=CLOSED and non-null closedAt; GET /v1/accounts?includeClosed=false excludes it "
            + "while includeClosed=true includes it; GET /postings remains readable; and PATCH rename, PATCH status, and POST transfer "
            + "return 422 ACCOUNT_CLOSED while repeat DELETE returns 409 Conflict.")
    void e2eAcc07And08_softCloseVisibilityAndClosedMutationGuards() {
        LedgerApiClient user = rootClient.registerAndAuthenticate("acc07", "ACC07 User");
        AccountResponse closing = user.createAccount("USD", 1_000L, "acc07-closing");
        AccountResponse peer = user.createAccount("USD", 0L, "acc07-peer");

        StepLogger.step("Given account balance is drained to 0 via a 1,000 transfer (leaving 1 immutable posting)", () -> {
            user.createTransfer(
                    IdGenerator.idempotencyKey("acc07-drain"),
                    LedgerDataFactory.transfer(closing.id(), peer.id(), 1_000L, "USD", "acc07-drain", "Drain before close")
            );
            assertThat(user.getAccount(closing.id()).balanceMinor())
                    .as("Expected closing account balance to be 0 before soft-close")
                    .isEqualTo(0L);
        });

        StepLogger.step("When DELETE /v1/accounts/{id} is called -> Expect 200 OK with status=CLOSED and non-null closedAt", () -> {
            AccountResponse closed = user.closeAccount(closing.id());
            assertThat(closed.status()).as("Expected status=CLOSED").isEqualTo("CLOSED");
            assertThat(closed.closedAt()).as("Expected non-null closedAt timestamp").isNotNull();
        });

        StepLogger.step("Then includeClosed=false hides it, includeClosed=true reveals it, and postings remain auditable", () -> {
            List<AccountResponse> defaultList = user.listAccounts(false);
            assertThat(defaultList)
                    .as("Expected closed account to be excluded when includeClosed=false")
                    .noneMatch(a -> a.id().equals(closing.id()));

            List<AccountResponse> allList = user.listAccounts(true);
            assertThat(allList)
                    .as("Expected closed account to be included when includeClosed=true")
                    .anyMatch(a -> a.id().equals(closing.id()) && "CLOSED".equals(a.status()));

            PagedPostingsResponse postings = user.getAccountPostings(closing.id(), 0, 10);
            assertThat(postings.totalElements())
                    .as("Expected immutable posting history to remain readable on CLOSED account")
                    .isEqualTo(1L);
        });

        StepLogger.step("And mutations on CLOSED account fail with 422 ACCOUNT_CLOSED (rename/status/transfer) and 409 (repeat DELETE)", () -> {
            assertProblem(user.renameAccountRaw(closing.id(), IdGenerator.externalRef("acc08-ren")), 422, "ACCOUNT_CLOSED");
            assertProblem(user.updateAccountStatusRaw(closing.id(), "ACTIVE"), 422, "ACCOUNT_CLOSED");

            CreateTransferRequest transferIntoClosed = LedgerDataFactory.transfer(
                    peer.id(), closing.id(), 100L, "USD", "acc08-xfer", "Transfer into closed account"
            );
            assertProblem(user.createTransferRaw(IdGenerator.idempotencyKey("acc08-xfer"), transferIntoClosed), 422, "ACCOUNT_CLOSED");

            Response repeatClose = user.closeAccountRaw(closing.id());
            assertThat(repeatClose.statusCode())
                    .as("Expected HTTP 409 Conflict when repeating DELETE on an already CLOSED account")
                    .isEqualTo(409);
            assertThat(repeatClose.as(ProblemDetailResponse.class).requestId()).isNotBlank();
        });
    }

    private static void assertProblem(Response response, int expectedStatus, String expectedErrorCode) {
        assertThat(response.statusCode())
                .as("Expected HTTP %d for errorCode=%s", expectedStatus, expectedErrorCode)
                .isEqualTo(expectedStatus);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.errorCode())
                .as("Expected ProblemDetail.errorCode=%s", expectedErrorCode)
                .isEqualTo(expectedErrorCode);
        assertThat(problem.requestId()).as("Expected non-blank ProblemDetail.requestId").isNotBlank();
    }
}
