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
import com.pranobkalita.e2e.runner.TestTags;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag(TestTags.NEGATIVE)
@Tag(TestTags.REGRESSION)
@DisplayName("Core Ledger Negative & Validation Rules E2E")
class LedgerNegativeRulesE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @DisplayName("Transfer exceeding balance returns 422 INSUFFICIENT_FUNDS and leaves balances unchanged")
    void insufficientFundsReturns422() {
        AccountResponse source = client.createAccount("USD", 1_000L, "e2e-neg-insuff-src");
        AccountResponse destination = client.createAccount("USD", 500L, "e2e-neg-insuff-dst");

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 1_001L, "USD", "e2e-insuff", "Overdraft attempt"
        );

        Response response = client.createTransferRaw(IdGenerator.idempotencyKey("insuff"), req);

        assertProblem(response, 422, "INSUFFICIENT_FUNDS");
        assertThat(client.getAccount(source.id()).balanceMinor()).isEqualTo(1_000L);
        assertThat(client.getAccount(destination.id()).balanceMinor()).isEqualTo(500L);
    }

    @Test
    @DisplayName("Transfer between accounts of different currencies returns 422 CURRENCY_MISMATCH")
    void currencyMismatchReturns422() {
        AccountResponse usdAccount = client.createAccount("USD", 5_000L, "e2e-neg-ccy-usd");
        AccountResponse eurAccount = client.createAccount("EUR", 5_000L, "e2e-neg-ccy-eur");

        CreateTransferRequest req = LedgerDataFactory.transfer(
                usdAccount.id(), eurAccount.id(), 1_000L, "USD", "e2e-ccy", "Cross-currency transfer attempt"
        );

        Response response = client.createTransferRaw(IdGenerator.idempotencyKey("ccy"), req);

        assertProblem(response, 422, "CURRENCY_MISMATCH");
    }

    @Test
    @DisplayName("Transfer with identical source and destination returns 422 SAME_ACCOUNT_TRANSFER")
    void sameAccountTransferReturns422() {
        AccountResponse account = client.createAccount("USD", 5_000L, "e2e-neg-same");

        CreateTransferRequest req = LedgerDataFactory.transfer(
                account.id(), account.id(), 500L, "USD", "e2e-same", "Self-transfer attempt"
        );

        Response response = client.createTransferRaw(IdGenerator.idempotencyKey("same"), req);

        assertProblem(response, 422, "SAME_ACCOUNT_TRANSFER");
    }

    @Test
    @DisplayName("POST /v1/transfers without Idempotency-Key header returns 400")
    void missingIdempotencyKeyReturns400() {
        AccountResponse source = client.createAccount("USD", 5_000L, "e2e-neg-nokey-src");
        AccountResponse destination = client.createAccount("USD", 1_000L, "e2e-neg-nokey-dst");

        CreateTransferRequest req = LedgerDataFactory.transfer(
                source.id(), destination.id(), 100L, "USD", "e2e-nokey", "Missing idempotency key"
        );

        Response response = client.createTransferRaw(null, req);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.requestId()).isNotBlank();
    }

    @Test
    @DisplayName("POST /v1/accounts with invalid currency returns 400")
    void invalidCurrencyReturns400() {
        CreateAccountRequest req = LedgerDataFactory.account("INVALID_CCY", 1_000L, "e2e-neg-badccy");

        Response response = client.createAccountRaw(req);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.requestId()).isNotBlank();
    }

    @Test
    @DisplayName("GET /v1/accounts/{unknown} returns 404 with ProblemDetail.requestId")
    void unknownAccountReturns404() {
        Response response = client.getAccountRaw(UUID.randomUUID());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.status()).isEqualTo(404);
        assertThat(problem.requestId()).isNotBlank();
    }

    @Test
    @DisplayName("GET /v1/journal-entries/{unknown} returns 404 with ProblemDetail.requestId")
    void unknownJournalEntryReturns404() {
        Response response = client.getJournalEntryRaw(UUID.randomUUID());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.status()).isEqualTo(404);
        assertThat(problem.requestId()).isNotBlank();
    }

    private static void assertProblem(Response response, int expectedStatus, String expectedErrorCode) {
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.errorCode()).isEqualTo(expectedErrorCode);
        assertThat(problem.requestId()).isNotBlank();
    }
}
