package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Business Rules & Validation")
@Tag(TestTags.NEGATIVE)
@Tag(TestTags.REGRESSION)
@DisplayName("Core Ledger Negative & Validation Rules E2E")
class LedgerNegativeRulesE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @Story("Overdraft protection")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Transfer exceeding balance returns 422 INSUFFICIENT_FUNDS and leaves balances unchanged")
    @Description("Given a source account with 1,000 USD and destination with 500 USD, when a transfer of 1,001 USD is attempted, "
            + "then the API rejects it with HTTP 422 (errorCode=INSUFFICIENT_FUNDS) and leaves both account balances unchanged.")
    void insufficientFundsReturns422() {
        StepLogger.param("sourceBalanceMinor", 1_000L);
        StepLogger.param("attemptedTransferMinor", 1_001L);
        StepLogger.param("expectedStatus", 422);
        StepLogger.param("expectedErrorCode", "INSUFFICIENT_FUNDS");

        AccountResponse source = StepLogger.step(
                "Given source account with 1,000 USD",
                () -> client.createAccount("USD", 1_000L, "e2e-neg-insuff-src")
        );
        AccountResponse destination = StepLogger.step(
                "Given destination account with 500 USD",
                () -> client.createAccount("USD", 500L, "e2e-neg-insuff-dst")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 1_001L, "USD", "e2e-insuff", "Overdraft attempt"
        );

        Response response = StepLogger.step(
                "When posting a 1,001 USD overdraft transfer",
                () -> client.createTransferRaw(IdGenerator.idempotencyKey("insuff"), req)
        );

        StepLogger.step("Then API returns 422 INSUFFICIENT_FUNDS and balances remain 1,000 / 500", () -> {
            assertProblem(response, 422, "INSUFFICIENT_FUNDS");
            assertThat(client.getAccount(source.id()).balanceMinor())
                    .as("Expected source balance unchanged at 1,000 after rejected overdraft")
                    .isEqualTo(1_000L);
            assertThat(client.getAccount(destination.id()).balanceMinor())
                    .as("Expected destination balance unchanged at 500 after rejected overdraft")
                    .isEqualTo(500L);
        });
    }

    @Test
    @Story("Currency integrity")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("Transfer between accounts of different currencies returns 422 CURRENCY_MISMATCH")
    @Description("Given a USD source account and a EUR destination account, when a USD transfer is attempted between them, "
            + "then the API rejects it with HTTP 422 (errorCode=CURRENCY_MISMATCH).")
    void currencyMismatchReturns422() {
        StepLogger.param("sourceCurrency", "USD");
        StepLogger.param("destinationCurrency", "EUR");
        StepLogger.param("expectedStatus", 422);
        StepLogger.param("expectedErrorCode", "CURRENCY_MISMATCH");

        AccountResponse usdAccount = StepLogger.step(
                "Given a funded USD source account",
                () -> client.createAccount("USD", 5_000L, "e2e-neg-ccy-usd")
        );
        AccountResponse eurAccount = StepLogger.step(
                "Given a funded EUR destination account",
                () -> client.createAccount("EUR", 5_000L, "e2e-neg-ccy-eur")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                usdAccount.id(), eurAccount.id(), 1_000L, "USD", "e2e-ccy", "Cross-currency transfer attempt"
        );

        Response response = StepLogger.step(
                "When posting a cross-currency USD -> EUR transfer",
                () -> client.createTransferRaw(IdGenerator.idempotencyKey("ccy"), req)
        );

        StepLogger.step("Then API returns 422 CURRENCY_MISMATCH with ProblemDetail.requestId",
                () -> assertProblem(response, 422, "CURRENCY_MISMATCH"));
    }

    @Test
    @Story("Self-transfer prevention")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("Transfer with identical source and destination returns 422 SAME_ACCOUNT_TRANSFER")
    @Description("Given an active USD account, when a transfer specifies the same account as both source and destination, "
            + "then the API rejects it with HTTP 422 (errorCode=SAME_ACCOUNT_TRANSFER).")
    void sameAccountTransferReturns422() {
        StepLogger.param("expectedStatus", 422);
        StepLogger.param("expectedErrorCode", "SAME_ACCOUNT_TRANSFER");

        AccountResponse account = StepLogger.step(
                "Given an active USD account with 5,000 minor units",
                () -> client.createAccount("USD", 5_000L, "e2e-neg-same")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                account.id(), account.id(), 500L, "USD", "e2e-same", "Self-transfer attempt"
        );

        Response response = StepLogger.step(
                "When posting a self-transfer where source == destination",
                () -> client.createTransferRaw(IdGenerator.idempotencyKey("same"), req)
        );

        StepLogger.step("Then API returns 422 SAME_ACCOUNT_TRANSFER with ProblemDetail.requestId",
                () -> assertProblem(response, 422, "SAME_ACCOUNT_TRANSFER"));
    }

    @Test
    @Story("Required headers validation")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST /v1/transfers without Idempotency-Key header returns 400")
    @Description("Given two active USD accounts, when POST /v1/transfers is called without the required Idempotency-Key header, "
            + "then the API returns HTTP 400 Bad Request with an RFC 7807 ProblemDetail containing requestId.")
    void missingIdempotencyKeyReturns400() {
        StepLogger.param("idempotencyKey", "<missing>");
        StepLogger.param("expectedStatus", 400);

        AccountResponse source = StepLogger.step(
                "Given active USD source account",
                () -> client.createAccount("USD", 5_000L, "e2e-neg-nokey-src")
        );
        AccountResponse destination = StepLogger.step(
                "Given active USD destination account",
                () -> client.createAccount("USD", 1_000L, "e2e-neg-nokey-dst")
        );

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 100L, "USD", "e2e-nokey", "Missing idempotency key"
        );

        Response response = StepLogger.step(
                "When POST /v1/transfers is sent without Idempotency-Key header",
                () -> client.createTransferRaw(null, req)
        );

        StepLogger.step("Then API returns 400 Bad Request with X-Request-Id and ProblemDetail.requestId", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 400 Bad Request when Idempotency-Key header is missing")
                    .isEqualTo(400);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.requestId()).as("Expected non-blank ProblemDetail.requestId").isNotBlank();
        });
    }

    @Test
    @Story("Input schema validation")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("POST /v1/accounts with invalid currency returns 400")
    @Description("When POST /v1/accounts is called with a non-ISO-4217 currency code ('INVALID_CCY'), "
            + "then the API returns HTTP 400 Bad Request with an RFC 7807 ProblemDetail containing requestId.")
    void invalidCurrencyReturns400() {
        StepLogger.param("currency", "INVALID_CCY");
        StepLogger.param("expectedStatus", 400);

        CreateAccountRequest req = LedgerDataFactory.account("INVALID_CCY", 1_000L, "e2e-neg-badccy");

        Response response = StepLogger.step(
                "When POST /v1/accounts is sent with invalid currency 'INVALID_CCY'",
                () -> client.createAccountRaw(req)
        );

        StepLogger.step("Then API returns 400 Bad Request with ProblemDetail.requestId", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 400 Bad Request for invalid currency")
                    .isEqualTo(400);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.requestId()).as("Expected non-blank ProblemDetail.requestId").isNotBlank();
        });
    }

    @Test
    @Story("Resource not found handling")
    @Severity(SeverityLevel.MINOR)
    @DisplayName("GET /v1/accounts/{unknown} returns 404 with ProblemDetail.requestId")
    @Description("When GET /v1/accounts/{id} is called with a random non-existent UUID, "
            + "then the API returns HTTP 404 Not Found with an RFC 7807 ProblemDetail containing status=404 and requestId.")
    void unknownAccountReturns404() {
        UUID unknownId = UUID.randomUUID();
        StepLogger.param("unknownAccountId", unknownId);
        StepLogger.param("expectedStatus", 404);

        Response response = StepLogger.step(
                "When GET /v1/accounts/{unknownId} is requested",
                () -> client.getAccountRaw(unknownId)
        );

        StepLogger.step("Then API returns 404 Not Found with ProblemDetail.requestId", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 404 Not Found for unknown account UUID")
                    .isEqualTo(404);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.status()).as("Expected ProblemDetail.status=404").isEqualTo(404);
            assertThat(problem.requestId()).as("Expected non-blank ProblemDetail.requestId").isNotBlank();
        });
    }

    @Test
    @Story("Resource not found handling")
    @Severity(SeverityLevel.MINOR)
    @DisplayName("GET /v1/journal-entries/{unknown} returns 404 with ProblemDetail.requestId")
    @Description("When GET /v1/journal-entries/{id} is called with a random non-existent UUID, "
            + "then the API returns HTTP 404 Not Found with an RFC 7807 ProblemDetail containing status=404 and requestId.")
    void unknownJournalEntryReturns404() {
        UUID unknownId = UUID.randomUUID();
        StepLogger.param("unknownJournalEntryId", unknownId);
        StepLogger.param("expectedStatus", 404);

        Response response = StepLogger.step(
                "When GET /v1/journal-entries/{unknownId} is requested",
                () -> client.getJournalEntryRaw(unknownId)
        );

        StepLogger.step("Then API returns 404 Not Found with ProblemDetail.requestId", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 404 Not Found for unknown journal entry UUID")
                    .isEqualTo(404);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.status()).as("Expected ProblemDetail.status=404").isEqualTo(404);
            assertThat(problem.requestId()).as("Expected non-blank ProblemDetail.requestId").isNotBlank();
        });
    }

    private static void assertProblem(Response response, int expectedStatus, String expectedErrorCode) {
        assertThat(response.statusCode())
                .as("Expected HTTP %d for errorCode=%s", expectedStatus, expectedErrorCode)
                .isEqualTo(expectedStatus);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                .as("Expected non-blank X-Request-Id header on error response")
                .isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.errorCode())
                .as("Expected ProblemDetail.errorCode to be %s", expectedErrorCode)
                .isEqualTo(expectedErrorCode);
        assertThat(problem.requestId())
                .as("Expected non-blank ProblemDetail.requestId")
                .isNotBlank();
    }
}
