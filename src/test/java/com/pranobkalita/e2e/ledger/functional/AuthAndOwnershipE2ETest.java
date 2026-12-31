package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.request.CreateTransferRequest;
import com.pranobkalita.e2e.ledger.model.request.LoginRequest;
import com.pranobkalita.e2e.ledger.model.request.RegisterRequest;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.AuthResponse;
import com.pranobkalita.e2e.ledger.model.response.UserProfileResponse;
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
    @Story("S03 — Cross-User Access & Debit Blocked (403 Anti-IDOR)")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("S03 — User B cannot GET or debit User A's account (403 Forbidden) and balance stays intact")
    @Description("Given User A owns accountA (USD, 5000) and User B owns accountB (USD, 100), "
            + "when User B calls GET /v1/accounts/{accountA} and POST /v1/transfers with sourceAccountId=accountA, "
            + "then both return 403 Forbidden and accountA balance remains 5000.")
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
                "Given User A owns accountA (USD, 5000)",
                () -> userA.createAccount("USD", 5_000L, "s03-acct-a")
        );
        AccountResponse accountB = StepLogger.step(
                "Given User B owns accountB (USD, 100)",
                () -> userB.createAccount("USD", 100L, "s03-acct-b")
        );

        StepLogger.step(
                "When User B calls GET /v1/accounts/{accountA} -> Expect 403 Forbidden",
                () -> {
                    Response getRes = userB.getAccountRaw(accountA.id());
                    assertThat(getRes.statusCode())
                            .as("Expected HTTP 403 Forbidden when User B reads User A's account")
                            .isEqualTo(403);
                }
        );

        StepLogger.step(
                "When User B attempts POST /v1/transfers debiting accountA -> Expect 403 Forbidden",
                () -> {
                    CreateTransferRequest maliciousTransfer = LedgerDataFactory.transfer(
                            accountA.id(), accountB.id(), 1_000L, "USD", "s03-idor", "Unauthorized cross-user debit"
                    );
                    Response xferRes = userB.createTransferRaw(IdGenerator.idempotencyKey("s03-idor"), maliciousTransfer);
                    assertThat(xferRes.statusCode())
                            .as("Expected HTTP 403 Forbidden when User B attempts to debit User A's account")
                            .isEqualTo(403);
                }
        );

        StepLogger.step(
                "Then accountA balance remains untouched at 5000",
                () -> assertThat(userA.getAccount(accountA.id()).balanceMinor())
                        .as("Expected User A's account balance to remain 5000 after blocked cross-user debit")
                        .isEqualTo(5_000L)
        );
    }
}
