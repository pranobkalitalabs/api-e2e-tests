package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.NotificationInboxResponse;
import com.pranobkalita.e2e.ledger.model.response.NotificationResponse;
import com.pranobkalita.e2e.runner.BaseE2ETest;
import com.pranobkalita.e2e.runner.StepLogger;
import com.pranobkalita.e2e.runner.TestTags;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Core Ledger API")
@Feature("Notifications & System Messages Inbox (v1.3)")
@DisplayName("Notifications & System Messages E2E (E2E-INBOX-01)")
class LedgerNotificationsInboxE2ETest extends BaseE2ETest {

    private final LedgerApiClient rootClient = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Tag(TestTags.REGRESSION)
    @Story("E2E-INBOX-01 — Unread Notifications & System Messages Lifecycle")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("E2E-INBOX-01 — Transfer creates NOTIFICATION, soft-close creates ACCOUNT_CLOSED MESSAGE; mark-read & read-all persist 0 unread")
    @Description("Given an authenticated user who posts a transfer (generating a NOTIFICATION) and soft-closes a zero-balance account "
            + "(generating an ACCOUNT_CLOSED MESSAGE), when GET /v1/notifications is called, then both unread counters are >= 1. "
            + "Marking one item read via PATCH /v1/notifications/{id}/read sets read=true, and PATCH /v1/notifications/read-all "
            + "clears all unread counters to 0 (verified on subsequent GET).")
    void e2eInbox01_notificationsAndMessagesReadLifecycle() {
        LedgerApiClient user = rootClient.registerAndAuthenticate("inbox01", "Inbox Test User");
        AccountResponse src = user.createAccount("USD", 5_000L, "inbox01-src");
        AccountResponse dst = user.createAccount("USD", 0L, "inbox01-dst");
        AccountResponse zeroAcc = user.createAccount("USD", 0L, "inbox01-zero");

        StepLogger.step("Given user posts a transfer (NOTIFICATION) and soft-closes a zero-balance account (ACCOUNT_CLOSED MESSAGE)", () -> {
            user.createTransfer(
                    IdGenerator.idempotencyKey("inbox01-xfer"),
                    LedgerDataFactory.transfer(src.id(), dst.id(), 500L, "USD", "inbox01-x", "Inbox trigger transfer")
            );
            user.closeAccount(zeroAcc.id());
        });

        NotificationInboxResponse initialInbox = StepLogger.step(
                "When GET /v1/notifications is called -> Expect unreadNotifications >= 1 and unreadMessages >= 1 (ACCOUNT_CLOSED)",
                () -> {
                    NotificationInboxResponse inbox = user.getInbox();
                    assertThat(inbox.unreadNotifications())
                            .as("Expected at least 1 unread NOTIFICATION after transfer")
                            .isGreaterThanOrEqualTo(1L);
                    assertThat(inbox.unreadMessages())
                            .as("Expected at least 1 unread MESSAGE after soft-closing account")
                            .isGreaterThanOrEqualTo(1L);
                    assertThat(inbox.items())
                            .as("Expected an ACCOUNT_CLOSED system message in inbox")
                            .anyMatch(n -> "MESSAGE".equals(n.kind()) && "ACCOUNT_CLOSED".equals(n.category()) && !n.read());
                    return inbox;
                }
        );

        StepLogger.step("When marking a single item read via PATCH /v1/notifications/{id}/read -> Expect read=true", () -> {
            NotificationResponse firstUnread = initialInbox.items().stream()
                    .filter(n -> !n.read())
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Expected at least one unread inbox item"));

            NotificationResponse marked = user.markNotificationRead(firstUnread.id());
            assertThat(marked.read()).as("Expected single notification to be marked read=true").isTrue();
        });

        StepLogger.step("When calling PATCH /v1/notifications/read-all -> Expect unreadNotifications=0 and unreadMessages=0 persisted", () -> {
            user.markAllNotificationsRead(null);

            NotificationInboxResponse afterAllRead = user.getInbox();
            assertThat(afterAllRead.unreadNotifications())
                    .as("Expected unreadNotifications=0 after read-all")
                    .isZero();
            assertThat(afterAllRead.unreadMessages())
                    .as("Expected unreadMessages=0 after read-all")
                    .isZero();
            assertThat(afterAllRead.items())
                    .as("Expected every inbox item to persist read=true")
                    .allMatch(NotificationResponse::read);
        });
    }
}
