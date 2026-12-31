package com.pranobkalita.e2e.ledger.client;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.request.LoginRequest;
import com.pranobkalita.e2e.ledger.model.request.RegisterRequest;
import com.pranobkalita.e2e.ledger.model.request.RenameAccountRequest;
import com.pranobkalita.e2e.ledger.model.request.ReverseJournalEntryRequest;
import com.pranobkalita.e2e.ledger.model.request.UpdateAccountStatusRequest;
import com.pranobkalita.e2e.ledger.model.request.UpdateProfileRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountLookupResponse;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.AuthResponse;
import com.pranobkalita.e2e.ledger.model.response.JournalEntryResponse;
import com.pranobkalita.e2e.ledger.model.response.NotificationInboxResponse;
import com.pranobkalita.e2e.ledger.model.response.NotificationResponse;
import com.pranobkalita.e2e.ledger.model.response.PagedPostingsResponse;
import com.pranobkalita.e2e.ledger.model.response.TransferResponse;
import com.pranobkalita.e2e.ledger.model.response.UserProfileResponse;
import com.pranobkalita.e2e.ledger.model.response.UsernameAvailabilityResponse;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;

/**
 * Reusable black-box HTTP client for {@code ledger-api}, supporting both unauthenticated
 * and Bearer-JWT-authenticated user-scoped instances.
 */
public final class LedgerApiClient {

    private static final Logger log = LoggerFactory.getLogger(LedgerApiClient.class);

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String IDEMPOTENCY_REPLAYED_HEADER = "Idempotency-Replayed";

    private final String bearerToken;

    public LedgerApiClient() {
        this(null);
    }

    public LedgerApiClient(String bearerToken) {
        this.bearerToken = bearerToken;
    }

    /**
     * Returns a new client instance scoped to the given Bearer JWT access token.
     */
    public LedgerApiClient authenticatedAs(String accessToken) {
        return new LedgerApiClient(accessToken);
    }

    /**
     * Registers a fresh isolated local user and returns a client authenticated as that user.
     */
    public LedgerApiClient registerAndAuthenticate(String emailPrefix, String fullName) {
        AuthResponse auth = register(LedgerDataFactory.registerUser(emailPrefix, fullName));
        return authenticatedAs(auth.accessToken());
    }

    private RequestSpecification spec() {
        return RequestSpecFactory.withBearerToken(bearerToken);
    }

    private RequestSpecification spec(String requestId) {
        return RequestSpecFactory.withBearerTokenAndRequestId(bearerToken, requestId);
    }

    // ---- Health & Observability ----

    public Response getHealth() {
        return given().spec(spec()).when().get(LedgerEndpoints.HEALTH);
    }

    public Response getHealth(String requestId) {
        return given().spec(spec(requestId)).when().get(LedgerEndpoints.HEALTH);
    }

    public Response getLiveness() {
        return given().spec(spec()).when().get(LedgerEndpoints.LIVENESS);
    }

    public Response getReadiness() {
        return given().spec(spec()).when().get(LedgerEndpoints.READINESS);
    }

    public Response getPrometheusMetrics() {
        return given().spec(spec()).accept("text/plain").when().get(LedgerEndpoints.PROMETHEUS);
    }

    // ---- Authentication ----

    public Response registerRaw(RegisterRequest request) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(request)
                .when()
                .post(LedgerEndpoints.AUTH_REGISTER);
    }

    public AuthResponse register(RegisterRequest request) {
        AuthResponse auth = registerRaw(request)
                .then()
                .statusCode(201)
                .extract()
                .as(AuthResponse.class);
        log.debug("Registered local user email={} id={}", request.email(), auth.user() != null ? auth.user().id() : null);
        return auth;
    }

    public Response loginRaw(LoginRequest request) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .body(request)
                .when()
                .post(LedgerEndpoints.AUTH_LOGIN);
    }

    public AuthResponse login(LoginRequest request) {
        return loginRaw(request)
                .then()
                .statusCode(200)
                .extract()
                .as(AuthResponse.class);
    }

    public Response getMeRaw() {
        return given().spec(spec()).when().get(LedgerEndpoints.AUTH_ME);
    }

    public UserProfileResponse getMe() {
        return getMeRaw()
                .then()
                .statusCode(200)
                .extract()
                .as(UserProfileResponse.class);
    }

    public Response checkUsernameAvailableRaw(String username) {
        return given()
                .spec(RequestSpecFactory.defaultSpec())
                .queryParam("username", username)
                .when()
                .get(LedgerEndpoints.AUTH_USERNAME_AVAILABLE);
    }

    public UsernameAvailabilityResponse checkUsernameAvailable(String username) {
        return checkUsernameAvailableRaw(username)
                .then()
                .statusCode(200)
                .extract()
                .as(UsernameAvailabilityResponse.class);
    }

    public Response updateProfileRaw(UpdateProfileRequest request) {
        return given()
                .spec(spec())
                .body(request)
                .when()
                .patch(LedgerEndpoints.AUTH_ME);
    }

    public UserProfileResponse updateProfile(UpdateProfileRequest request) {
        return updateProfileRaw(request)
                .then()
                .statusCode(200)
                .extract()
                .as(UserProfileResponse.class);
    }

    public Response verifyKycRaw() {
        return given()
                .spec(spec())
                .when()
                .post(LedgerEndpoints.AUTH_ME_KYC);
    }

    public UserProfileResponse verifyKyc() {
        return verifyKycRaw()
                .then()
                .statusCode(200)
                .extract()
                .as(UserProfileResponse.class);
    }

    // ---- Accounts ----

    public Response listAccountsRaw() {
        return given().spec(spec()).when().get(LedgerEndpoints.ACCOUNTS);
    }

    public Response listAccountsRaw(String requestId) {
        return given().spec(spec(requestId)).when().get(LedgerEndpoints.ACCOUNTS);
    }

    public Response listAccountsRaw(boolean includeClosed) {
        return given()
                .spec(spec())
                .queryParam("includeClosed", includeClosed)
                .when()
                .get(LedgerEndpoints.ACCOUNTS);
    }

    public List<AccountResponse> listAccounts(boolean includeClosed) {
        AccountResponse[] accounts = listAccountsRaw(includeClosed)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountResponse[].class);
        return Arrays.asList(accounts);
    }

    public Response createAccountRaw(CreateAccountRequest request) {
        return given()
                .spec(spec())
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
        return given().spec(spec()).when().get(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
    }

    public Response getAccountRaw(UUID accountId, String requestId) {
        return given().spec(spec(requestId)).when().get(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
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
                .spec(spec())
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

    public Response renameAccountRaw(UUID accountId, String newExternalRef) {
        return given()
                .spec(spec())
                .body(new RenameAccountRequest(newExternalRef))
                .when()
                .patch(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
    }

    public AccountResponse renameAccount(UUID accountId, String newExternalRef) {
        return renameAccountRaw(accountId, newExternalRef)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountResponse.class);
    }

    public Response closeAccountRaw(UUID accountId) {
        return given()
                .spec(spec())
                .when()
                .delete(LedgerEndpoints.ACCOUNT_BY_ID, accountId);
    }

    public AccountResponse closeAccount(UUID accountId) {
        return closeAccountRaw(accountId)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountResponse.class);
    }

    public Response lookupAccountRaw(String accountNumber) {
        return given()
                .spec(spec())
                .queryParam("accountNumber", accountNumber)
                .when()
                .get(LedgerEndpoints.ACCOUNT_LOOKUP);
    }

    public AccountLookupResponse lookupAccount(String accountNumber) {
        return lookupAccountRaw(accountNumber)
                .then()
                .statusCode(200)
                .extract()
                .as(AccountLookupResponse.class);
    }

    public Response getAccountPostingsRaw(UUID accountId, int page, int size) {
        return given()
                .spec(spec())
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

    // ---- Transfers & Journal Entries ----

    public Response createTransferRaw(String idempotencyKey, CreateTransferRequest request) {
        RequestSpecification reqSpec = given()
                .spec(spec())
                .body(request);
        if (idempotencyKey != null) {
            reqSpec.header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
        return reqSpec.when().post(LedgerEndpoints.TRANSFERS);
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
        return given().spec(spec()).when().get(LedgerEndpoints.JOURNAL_ENTRY_BY_ID, journalEntryId);
    }

    public JournalEntryResponse getJournalEntry(UUID journalEntryId) {
        return getJournalEntryRaw(journalEntryId)
                .then()
                .statusCode(200)
                .extract()
                .as(JournalEntryResponse.class);
    }

    public Response reverseJournalEntryRaw(UUID journalEntryId, String idempotencyKey, String reason) {
        RequestSpecification reqSpec = given()
                .spec(spec())
                .body(new ReverseJournalEntryRequest(reason));
        if (idempotencyKey != null) {
            reqSpec.header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
        return reqSpec.when().post(LedgerEndpoints.JOURNAL_ENTRY_REVERSE, journalEntryId);
    }

    public JournalEntryResponse reverseJournalEntry(UUID journalEntryId, String idempotencyKey, String reason) {
        return reverseJournalEntryRaw(journalEntryId, idempotencyKey, reason)
                .then()
                .statusCode(201)
                .extract()
                .as(JournalEntryResponse.class);
    }

    // ---- Notifications & System Messages ----

    public Response getInboxRaw(String kind) {
        RequestSpecification reqSpec = given().spec(spec());
        if (kind != null && !kind.isBlank()) {
            reqSpec.queryParam("kind", kind);
        }
        return reqSpec.when().get(LedgerEndpoints.NOTIFICATIONS);
    }

    public NotificationInboxResponse getInbox() {
        return getInboxRaw(null)
                .then()
                .statusCode(200)
                .extract()
                .as(NotificationInboxResponse.class);
    }

    public NotificationInboxResponse getInbox(String kind) {
        return getInboxRaw(kind)
                .then()
                .statusCode(200)
                .extract()
                .as(NotificationInboxResponse.class);
    }

    public Response markNotificationReadRaw(UUID notificationId) {
        return given()
                .spec(spec())
                .when()
                .patch(LedgerEndpoints.NOTIFICATION_MARK_READ, notificationId);
    }

    public NotificationResponse markNotificationRead(UUID notificationId) {
        return markNotificationReadRaw(notificationId)
                .then()
                .statusCode(200)
                .extract()
                .as(NotificationResponse.class);
    }

    public Response markAllNotificationsReadRaw(String kind) {
        RequestSpecification reqSpec = given().spec(spec());
        if (kind != null && !kind.isBlank()) {
            reqSpec.queryParam("kind", kind);
        }
        return reqSpec.when().patch(LedgerEndpoints.NOTIFICATIONS_READ_ALL);
    }

    public void markAllNotificationsRead(String kind) {
        markAllNotificationsReadRaw(kind).then().statusCode(204);
    }
}
