package com.pranobkalita.e2e.ledger.client;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.request.ReverseJournalEntryRequest;
import com.pranobkalita.e2e.ledger.model.request.UpdateAccountStatusRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.JournalEntryResponse;
import com.pranobkalita.e2e.ledger.model.response.PagedPostingsResponse;
import com.pranobkalita.e2e.ledger.model.response.TransferResponse;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

import static io.restassured.RestAssured.given;

/**
 * Reusable black-box HTTP client for {@code ledger-api}.
 */
public final class LedgerApiClient {

    private static final Logger log = LoggerFactory.getLogger(LedgerApiClient.class);

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String IDEMPOTENCY_REPLAYED_HEADER = "Idempotency-Replayed";

    public Response getHealth() {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .when()
                .get(LedgerEndpoints.HEALTH);
    }

    public Response getHealth(String requestId) {
        return given()
                .spec(RequestSpecFactory.withRequestId(requestId))
                .when()
                .get(LedgerEndpoints.HEALTH);
    }

    public Response getReadiness() {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .when()
                .get(LedgerEndpoints.READINESS);
    }

    public Response getPrometheusMetrics() {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .accept("text/plain")
                .when()
                .get(LedgerEndpoints.PROMETHEUS);
    }

    public Response createAccountRaw(CreateAccountRequest request) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(request)
                .when()
                .post(LedgerEndpoints.ACCOUNTS);
    }

    public AccountResponse createAccount(String currency, long initialBalanceMinor, String externalRefPrefix) {
        CreateAccountRequest req = LedgerDataFactory.account(currency, initialBalanceMinor, externalRefPrefix);
        AccountResponse created = createAccountRaw(req)
                .then()
                .statusCode(201)
                .extract()
                .as(AccountResponse.class);
        log.debug("Created account id={} currency={} balanceMinor={}", created.id(), created.currency(), created.balanceMinor());
        return created;
    }

    public Response getAccountRaw(UUID accountId) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .when()
                .get(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
    }

    public Response getAccountRaw(UUID accountId, String requestId) {
        return given()
                .spec(RequestSpecFactory.withRequestId(requestId))
                .when()
                .get(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
    }

    public AccountResponse getAccount(UUID accountId) {
        return getAccountRaw(accountId)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountResponse.class);
    }

    public Response updateAccountStatusRaw(UUID accountId, String status) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(new UpdateAccountStatusRequest(status))
                .when()
                .patch(LedgerEndpoints.ACCOUNT_STATUS, accountId);
    }

    public AccountResponse updateAccountStatus(UUID accountId, String status) {
        return updateAccountStatusRaw(accountId, status)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountResponse.class);
    }

    public Response getAccountPostingsRaw(UUID accountId, int page, int size) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .queryParam("page", page)
                .queryParam("size", size)
                .when()
                .get(LedgerEndpoints.ACCOUNT_POSTINGS, accountId);
    }

    public PagedPostingsResponse getAccountPostings(UUID accountId, int page, int size) {
        return getAccountPostingsRaw(accountId, page, size)
                .then()
                .statusCode(200)
                .extract()
                .as(PagedPostingsResponse.class);
    }

    public Response createTransferRaw(String idempotencyKey, CreateTransferRequest request) {
        RequestSpecification spec = given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(request);
        if (idempotencyKey != null) {
            spec.header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
        return spec.when().post(LedgerEndpoints.TRANSFERS);
    }

    public TransferResponse createTransfer(String idempotencyKey, CreateTransferRequest request) {
        TransferResponse transfer = createTransferRaw(idempotencyKey, request)
                .then()
                .statusCode(201)
                .extract()
                .as(TransferResponse.class);
        log.debug("Posted transfer journalEntryId={} status={}", transfer.journalEntryId(), transfer.status());
        return transfer;
    }

    public Response getJournalEntryRaw(UUID journalEntryId) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .when()
                .get(LedgerEndpoints.JOURNAL_ENTRY_BY_ID, journalEntryId);
    }

    public JournalEntryResponse getJournalEntry(UUID journalEntryId) {
        return getJournalEntryRaw(journalEntryId)
                .then()
                .statusCode(200)
                .extract()
                .as(JournalEntryResponse.class);
    }

    public Response reverseJournalEntryRaw(UUID journalEntryId, String idempotencyKey, String reason) {
        RequestSpecification spec = given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(new ReverseJournalEntryRequest(reason));
        if (idempotencyKey != null) {
            spec.header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
        return spec.when().post(LedgerEndpoints.JOURNAL_ENTRY_REVERSE, journalEntryId);
    }

    public JournalEntryResponse reverseJournalEntry(UUID journalEntryId, String idempotencyKey, String reason) {
        return reverseJournalEntryRaw(journalEntryId, idempotencyKey, reason)
                .then()
                .statusCode(201)
                .extract()
                .as(JournalEntryResponse.class);
    }
}
