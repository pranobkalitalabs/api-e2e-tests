package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.request.LoginRequest;
import com.pranobkalita.e2e.ledger.model.request.RegisterRequest;
import com.pranobkalita.e2e.ledger.model.request.UpdateProfileRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.AuthResponse;
import com.pranobkalita.e2e.ledger.model.response.NotificationInboxResponse;
import com.pranobkalita.e2e.ledger.model.response.UserProfileResponse;
import com.pranobkalita.e2e.ledger.model.response.UsernameAvailabilityResponse;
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
@Feature("Authentication & Ownership (Anti-IDOR)")
@DisplayName("Authentication & Ownership (Anti-IDOR) E2E (S01-S03)")
class AuthAndOwnershipE2ETest extends BaseE2ETest {

    private final LedgerApiClient unauthenticatedClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S01 — Unauthenticated Request Blocked (401)")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("S01 — Unauthenticated GET /v1/accounts returns 401 with RFC 7807 title='Unauthorized' and requestId='trace-01'")
    @Description("Given no Authorization header and X-Request-Id: trace-01, when GET /v1/accounts is called, "
            + "then the API returns HTTP 401 Unauthorized with RFC 7807 title='Unauthorized' and requestId='trace-01'.")
    void s01_unauthenticatedRequestBlocked401() {
        String traceId = "trace-01";
        StepLogger.param("X-Request-Id", traceId);
        StepLogger.param("expectedStatus", 401);

        Response response = StepLogger.step(
                "When GET /v1/accounts is called without Authorization header and X-Request-Id=trace-01",
                () -> unauthenticatedClient.listAccountsRaw(traceId)
        );

        StepLogger.step("Then API returns 401 Unauthorized with title='Unauthorized' and requestId='trace-01'", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 401 Unauthorized when Authorization header is omitted")
                    .isEqualTo(401);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                    .as("Expected X-Request-Id response header to echo 'trace-01'")
                    .isEqualTo(traceId);

            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.status()).as("Expected ProblemDetail.status=401").isEqualTo(401);
            assertThat(problem.title()).as("Expected ProblemDetail.title='Unauthorized'").isEqualTo("Unauthorized");
            assertThat(problem.requestId()).as("Expected ProblemDetail.requestId='trace-01'").isEqualTo(traceId);
        });
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("S02 — Register, Login, Profile & Auth Negative Guards")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("S02 — Register (201) -> Login (200) -> Profile (200 LOCAL), duplicate email (409), wrong password (401)")
    @Description("Given a unique email and strong password (>= 8 chars), when POST /v1/auth/register -> POST /v1/auth/login -> GET /v1/auth/me, "
            + "then register returns 201 + Bearer JWT, login returns 200 + fresh Bearer JWT, and /me returns 200 with matching email & provider=LOCAL. "
            + "Negative checks: duplicate email on register returns 409 Conflict; wrong password on login returns 401 Unauthorized.")
    void s02_registerLoginProfileAndAuthNegatives() {
        RegisterRequest registerReq = LedgerDataFactory.registerUser("s02", "S02 Test User");
        StepLogger.param("email", registerReq.email());
        StepLogger.param("expectedProvider", "LOCAL");

        AuthResponse registered = StepLogger.step(
                "When POST /v1/auth/register is called with unique email and strong password -> Expect 201 + Bearer JWT",
                () -> {
                    Response raw = unauthenticatedClient.registerRaw(registerReq);
                    assertThat(raw.statusCode())
                            .as("Expected HTTP 201 Created on user registration")
                            .isEqualTo(201);
                    AuthResponse body = raw.as(AuthResponse.class);
                    assertThat(body.accessToken()).as("Expected non-blank accessToken from register").isNotBlank();
                    assertThat(body.tokenType()).as("Expected tokenType=Bearer").isEqualToIgnoringCase("Bearer");
                    return body;
                }
        );

        AuthResponse loggedIn = StepLogger.step(
                "When POST /v1/auth/login is called with valid credentials -> Expect 200 + fresh Bearer JWT",
                () -> {
                    Response raw = unauthenticatedClient.loginRaw(new LoginRequest(registerReq.email(), registerReq.password()));
                    assertThat(raw.statusCode())
                            .as("Expected HTTP 200 OK on valid login")
                            .isEqualTo(200);
                    AuthResponse body = raw.as(AuthResponse.class);
                    assertThat(body.accessToken()).as("Expected non-blank accessToken from login").isNotBlank();
                    assertThat(body.tokenType()).as("Expected tokenType=Bearer").isEqualToIgnoringCase("Bearer");
                    return body;
                }
        );

        StepLogger.step(
                "When GET /v1/auth/me is called with login Bearer JWT -> Expect 200 with matching email and provider=LOCAL",
                () -> {
                    LedgerApiClient authed = unauthenticatedClient.authenticatedAs(loggedIn.accessToken());
                    Response raw = authed.getMeRaw();
                    assertThat(raw.statusCode()).as("Expected HTTP 200 OK from /v1/auth/me").isEqualTo(200);
                    UserProfileResponse profile = raw.as(UserProfileResponse.class);
                    assertThat(profile.email())
                            .as("Expected profile email to match registered email")
                            .isEqualTo(registerReq.email());
                    assertThat(profile.provider())
                            .as("Expected auth provider to be LOCAL")
                            .isEqualTo("LOCAL");
                    assertThat(registered.accessToken()).isNotBlank();
                }
        );

        StepLogger.step(
                "Negative check: When registering the same email again -> Expect 409 Conflict",
                () -> {
                    Response duplicateRaw = unauthenticatedClient.registerRaw(registerReq);
                    assertThat(duplicateRaw.statusCode())
                            .as("Expected HTTP 409 Conflict when registering duplicate email")
                            .isEqualTo(409);
                }
        );

        StepLogger.step(
                "Negative check: When logging in with wrong password -> Expect 401 Unauthorized",
                () -> {
                    Response wrongPassRaw = unauthenticatedClient.loginRaw(
                            new LoginRequest(registerReq.email(), "Wrong!Password999")
                    );
                    assertThat(wrongPassRaw.statusCode())
                            .as("Expected HTTP 401 Unauthorized for incorrect password")
                            .isEqualTo(401);
                }
        );
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Tag(TestTags.NEGATIVE)
    @Story("S03 / E2E-AUTH-06 — Cross-User Access, Mutations & Journal Entry Blocked (403 Anti-IDOR)")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("S03 / E2E-AUTH-06 — User B cannot GET, PATCH, DELETE, freeze, read postings, debit, or read/reverse User A's entries (403)")
    @Description("Given User A owns accountA (USD, 5000) and a posted journalEntryA, and User B owns accountB (USD, 100), "
            + "when User B calls GET/PATCH/DELETE/PATCH-status/GET-postings on accountA, debits accountA via POST /v1/transfers, "
            + "or reads/reverses User A's journalEntryA, then every cross-user attempt fails with 403 Forbidden and accountA balance remains intact.")
    void s03_crossUserAccessAndDebitBlocked403() {
        StepLogger.param("accountAInitialBalanceMinor", 5_000L);
        StepLogger.param("accountBInitialBalanceMinor", 100L);
        StepLogger.param("expectedStatus", 403);

        LedgerApiClient userA = StepLogger.step(
                "Given User A is registered and authenticated",
                () -> unauthenticatedClient.registerAndAuthenticate("s03-user-a", "User A")
        );
        LedgerApiClient userB = StepLogger.step(
                "Given User B is registered and authenticated",
                () -> unauthenticatedClient.registerAndAuthenticate("s03-user-b", "User B")
        );

        AccountResponse accountA = StepLogger.step(
                "Given User A owns accountA (USD, 5000), accountA2 (USD, 0), and a posted journalEntryA (1000)",
                () -> userA.createAccount("USD", 5_000L, "s03-acct-a")
        );
        AccountResponse accountA2 = userA.createAccount("USD", 0L, "s03-acct-a2");
        var journalEntryA = userA.createTransfer(
                IdGenerator.idempotencyKey("s03-usera-xfer"),
                LedgerDataFactory.transfer(accountA.id(), accountA2.id(), 1_000L, "USD", "s03-a-xfer", "User A internal transfer")
        );
        AccountResponse accountB = StepLogger.step(
                "Given User B owns accountB (USD, 100)",
                () -> userB.createAccount("USD", 100L, "s03-acct-b")
        );

        StepLogger.step("When User B calls GET, PATCH rename, PATCH status, DELETE, and GET postings on accountA -> Expect 403 Forbidden", () -> {
            assertThat(userB.getAccountRaw(accountA.id()).statusCode())
                    .as("Expected 403 when User B reads User A's account").isEqualTo(403);
            assertThat(userB.renameAccountRaw(accountA.id(), IdGenerator.externalRef("s03-hijack")).statusCode())
                    .as("Expected 403 when User B renames User A's account").isEqualTo(403);
            assertThat(userB.updateAccountStatusRaw(accountA.id(), "FROZEN").statusCode())
                    .as("Expected 403 when User B freezes User A's account").isEqualTo(403);
            assertThat(userB.closeAccountRaw(accountA.id()).statusCode())
                    .as("Expected 403 when User B soft-closes User A's account").isEqualTo(403);
            assertThat(userB.getAccountPostingsRaw(accountA.id(), 0, 10).statusCode())
                    .as("Expected 403 when User B reads User A's account postings").isEqualTo(403);
        });

        StepLogger.step("When User B attempts POST /v1/transfers debiting accountA -> Expect 403 Forbidden", () -> {
            CreateTransferRequest maliciousTransfer = LedgerDataFactory.transfer(
                    accountA.id(), accountB.id(), 1_000L, "USD", "s03-idor", "Unauthorized cross-user debit"
            );
            Response xferRes = userB.createTransferRaw(IdGenerator.idempotencyKey("s03-idor"), maliciousTransfer);
            assertThat(xferRes.statusCode())
                    .as("Expected HTTP 403 Forbidden when User B attempts to debit User A's account")
                    .isEqualTo(403);
        });

        StepLogger.step("When User B calls GET or POST /reverse on User A's journalEntryA -> Expect 403 Forbidden", () -> {
            assertThat(userB.getJournalEntryRaw(journalEntryA.journalEntryId()).statusCode())
                    .as("Expected 403 when User B reads User A's journal entry").isEqualTo(403);
            assertThat(userB.reverseJournalEntryRaw(journalEntryA.journalEntryId(), IdGenerator.idempotencyKey("s03-rev"), "Hijack reverse").statusCode())
                    .as("Expected 403 when User B attempts to reverse User A's journal entry").isEqualTo(403);
        });

        StepLogger.step(
                "Then accountA balance remains untouched at 4000",
                () -> assertThat(userA.getAccount(accountA.id()).balanceMinor())
                        .as("Expected User A's account balance to remain 4000 after all blocked cross-user attempts")
                        .isEqualTo(4_000L)
        );
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("E2E-AUTH-07 — Username Availability & Username Login")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("E2E-AUTH-07 — GET /v1/auth/username-available returns true before and false after register; login via username returns 200 + JWT")
    @Description("Given a fresh unique username, when GET /v1/auth/username-available is checked before registration -> available=true. "
            + "After registering with that username, availability returns false, and POST /v1/auth/login with identifier=username returns 200 + Bearer JWT.")
    void e2eAuth07_usernameAvailabilityAndUsernameLogin() {
        String username = IdGenerator.uniqueUsername("e2euser");
        StepLogger.param("username", username);

        StepLogger.step("When checking username availability before registration -> Expect available=true", () -> {
            UsernameAvailabilityResponse avail = unauthenticatedClient.checkUsernameAvailable(username);
            assertThat(avail.available())
                    .as("Expected fresh username '%s' to be available before registration", username)
                    .isTrue();
        });

        RegisterRequest registerReq = LedgerDataFactory.registerUserWithUsername("auth07", "Auth07 User", username);
        StepLogger.step("When registering with that username -> Expect 201 and subsequent availability=false", () -> {
            AuthResponse registered = unauthenticatedClient.register(registerReq);
            assertThat(registered.user().username())
                    .as("Expected registered user profile to store username")
                    .isEqualTo(username);

            UsernameAvailabilityResponse afterAvail = unauthenticatedClient.checkUsernameAvailable(username);
            assertThat(afterAvail.available())
                    .as("Expected username '%s' to be unavailable after registration", username)
                    .isFalse();
        });

        StepLogger.step("When logging in using username (not email) -> Expect 200 + JWT and valid /v1/auth/me", () -> {
            AuthResponse loggedIn = unauthenticatedClient.login(LoginRequest.withIdentifier(username, registerReq.password()));
            assertThat(loggedIn.accessToken()).as("Expected Bearer JWT from username login").isNotBlank();
            UserProfileResponse me = unauthenticatedClient.authenticatedAs(loggedIn.accessToken()).getMe();
            assertThat(me.username()).as("Expected /me username to match").isEqualTo(username);
            assertThat(me.email()).as("Expected /me email to match").isEqualTo(registerReq.email());
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("E2E-AUTH-08 — Profile Edit & 18+ KYC Verification (Adult VERIFIED vs Underage REJECTED)")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("E2E-AUTH-08 — Adult DOB + GB nationality passes KYC (VERIFIED + KYC_VERIFIED message); underage DOB fails KYC (REJECTED + KYC_REJECTED message)")
    @Description("Given a newly registered adult user, when PATCH /v1/auth/me saves DOB (1992-05-15) & nationality=GB and POST /v1/auth/me/kyc is called, "
            + "then kycStatus transitions to VERIFIED with a KYC_VERIFIED system message. "
            + "Given an underage user (DOB 2015-06-01), POST /v1/auth/me/kyc transitions to REJECTED with a KYC_REJECTED system message.")
    void e2eAuth08_profileEditAnd18PlusKycVerification() {
        LedgerApiClient adultUser = unauthenticatedClient.registerAndAuthenticate("kyc-adult", "Adult KYC User");
        LedgerApiClient minorUser = unauthenticatedClient.registerAndAuthenticate("kyc-minor", "Minor KYC User");

        StepLogger.step("When adult user saves DOB=1992-05-15 & nationality=GB and runs KYC -> Expect VERIFIED + KYC_VERIFIED message", () -> {
            UserProfileResponse updated = adultUser.updateProfile(new UpdateProfileRequest("Adult KYC User", null, "1992-05-15", "GB"));
            assertThat(updated.dateOfBirth()).as("Expected persisted adult DOB").isEqualTo("1992-05-15");
            assertThat(updated.nationality()).as("Expected persisted nationality GB").isEqualTo("GB");

            UserProfileResponse verified = adultUser.verifyKyc();
            assertThat(verified.kycStatus()).as("Expected adult kycStatus=VERIFIED").isEqualTo("VERIFIED");
            assertThat(verified.kycVerifiedAt()).as("Expected non-null kycVerifiedAt timestamp").isNotNull();

            NotificationInboxResponse messages = adultUser.getInbox("MESSAGE");
            assertThat(messages.items())
                    .as("Expected KYC_VERIFIED system message in adult user's inbox")
                    .anyMatch(n -> "MESSAGE".equals(n.kind()) && "KYC_VERIFIED".equals(n.category()));
        });

        StepLogger.step("When underage user saves DOB=2015-06-01 & nationality=GB and runs KYC -> Expect REJECTED + KYC_REJECTED message", () -> {
            minorUser.updateProfile(new UpdateProfileRequest("Minor KYC User", null, "2015-06-01", "GB"));
            UserProfileResponse rejected = minorUser.verifyKyc();
            assertThat(rejected.kycStatus()).as("Expected underage kycStatus=REJECTED").isEqualTo("REJECTED");

            NotificationInboxResponse messages = minorUser.getInbox("MESSAGE");
            assertThat(messages.items())
                    .as("Expected KYC_REJECTED system message in underage user's inbox")
                    .anyMatch(n -> "MESSAGE".equals(n.kind()) && "KYC_REJECTED".equals(n.category()));
        });
    }
}
