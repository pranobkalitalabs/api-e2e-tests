package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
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
@Feature("Health & Observability")
@Tag(TestTags.OBSERVABILITY)
@DisplayName("Health, Observability & Request-ID Propagation E2E")
class HealthAndObservabilityE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @Story("Health probe & correlation ID propagation")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("GET /actuator/health returns 200 UP and echoes X-Request-Id")
    @Description("Given a running ledger-api instance, when GET /actuator/health is called with a custom X-Request-Id header, "
            + "then the API returns HTTP 200 with status=UP and echoes the exact X-Request-Id header.")
    void healthEndpointIsUpAndEchoesRequestId() {
        String requestId = IdGenerator.requestId("e2e-health");
        StepLogger.param("X-Request-Id", requestId);
        StepLogger.param("expectedStatus", 200);

        Response response = StepLogger.step(
                "When GET /actuator/health is requested with custom X-Request-Id",
                () -> client.getHealth(requestId)
        );

        StepLogger.step("Then response is 200 UP and echoes the same X-Request-Id header", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 200 OK from /actuator/health")
                    .isEqualTo(200);
            assertThat(response.jsonPath().getString("status"))
                    .as("Expected health status to be UP")
                    .isEqualTo("UP");
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                    .as("Expected response X-Request-Id header to echo the client-provided request ID")
                    .isEqualTo(requestId);
        });
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Story("Liveness probe")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("GET /actuator/health/liveness returns 200 UP")
    @Description("Given a running ledger-api instance, when GET /actuator/health/liveness is called, "
            + "then the API returns HTTP 200 with status=UP and a non-blank X-Request-Id header.")
    void livenessEndpointIsUp() {
        StepLogger.param("expectedStatus", 200);

        Response response = StepLogger.step(
                "When GET /actuator/health/liveness is requested",
                client::getLiveness
        );

        StepLogger.step("Then liveness probe reports 200 UP with X-Request-Id", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 200 OK from /actuator/health/liveness")
                    .isEqualTo(200);
            assertThat(response.jsonPath().getString("status"))
                    .as("Expected liveness status to be UP")
                    .isEqualTo("UP");
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                    .as("Expected non-blank X-Request-Id header on liveness response")
                    .isNotBlank();
        });
    }

    @Test
    @Tag(TestTags.SMOKE)
    @Story("Readiness probe")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("GET /actuator/health/readiness returns 200 UP")
    @Description("Given a running ledger-api instance, when GET /actuator/health/readiness is called, "
            + "then the API returns HTTP 200 with status=UP and a non-blank X-Request-Id header.")
    void readinessEndpointIsUp() {
        StepLogger.param("expectedStatus", 200);

        Response response = StepLogger.step(
                "When GET /actuator/health/readiness is requested",
                client::getReadiness
        );

        StepLogger.step("Then readiness probe reports 200 UP with X-Request-Id", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 200 OK from /actuator/health/readiness")
                    .isEqualTo(200);
            assertThat(response.jsonPath().getString("status"))
                    .as("Expected readiness status to be UP")
                    .isEqualTo("UP");
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                    .as("Expected non-blank X-Request-Id header on readiness response")
                    .isNotBlank();
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("Prometheus custom ledger metrics")
    @Severity(SeverityLevel.NORMAL)
    @DisplayName("GET /actuator/prometheus exposes custom ledger metrics")
    @Description("Given at least one created account and posted transfer, when GET /actuator/prometheus is scraped, "
            + "then the response is HTTP 200 and exposes both ledger_accounts_total and ledger_transfers_posted_total metrics.")
    void prometheusExposesLedgerMetrics() {
        StepLogger.param("expectedMetrics", "ledger_accounts_total, ledger_transfers_posted_total");

        StepLogger.step("Given at least one isolated account pair and posted transfer exist", () -> {
            LedgerApiClient authed = client.registerAndAuthenticate("metrics", "Metrics Probe User");
            AccountResponse src = authed.createAccount("USD", 1_000L, "e2e-metrics-src");
            AccountResponse dst = authed.createAccount("USD", 0L, "e2e-metrics-dst");
            authed.createTransfer(
                    IdGenerator.idempotencyKey("metrics"),
                    LedgerDataFactory.transfer(src.id(), dst.id(), 100L, "USD", "metrics", "Metric smoke transfer")
            );
        });

        Response response = StepLogger.step(
                "When GET /actuator/prometheus is scraped",
                client::getPrometheusMetrics
        );

        StepLogger.step("Then HTTP 200 body contains ledger_accounts_total and ledger_transfers_posted_total", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 200 OK from /actuator/prometheus")
                    .isEqualTo(200);
            assertThat(response.body().asString())
                    .as("Expected Prometheus scrape to include custom ledger counters")
                    .contains("ledger_accounts_total")
                    .contains("ledger_transfers_posted_total");
        });
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @Story("RFC 7807 error correlation")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("RFC 7807 ProblemDetail error responses echo X-Request-Id in header and requestId in body")
    @Description("Given an unknown account UUID, when GET /v1/accounts/{id} is called with a custom X-Request-Id, "
            + "then the API returns HTTP 404 RFC 7807 ProblemDetail echoing X-Request-Id in both the response header and body.requestId.")
    void problemDetailPropagatesRequestId() {
        String requestId = IdGenerator.requestId("e2e-404");
        UUID unknownAccountId = UUID.randomUUID();
        StepLogger.param("X-Request-Id", requestId);
        StepLogger.param("unknownAccountId", unknownAccountId);
        StepLogger.param("expectedStatus", 404);

        LedgerApiClient authed = client.registerAndAuthenticate("obs-404", "Observability User");
        Response response = StepLogger.step(
                "When GET /v1/accounts/{unknownId} is requested with custom X-Request-Id",
                () -> authed.getAccountRaw(unknownAccountId, requestId)
        );

        StepLogger.step("Then 404 ProblemDetail echoes X-Request-Id in header and requestId field", () -> {
            assertThat(response.statusCode())
                    .as("Expected HTTP 404 Not Found for unknown account UUID")
                    .isEqualTo(404);
            assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER))
                    .as("Expected X-Request-Id response header to match request")
                    .isEqualTo(requestId);

            ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
            assertThat(problem.status())
                    .as("Expected ProblemDetail.status to be 404")
                    .isEqualTo(404);
            assertThat(problem.requestId())
                    .as("Expected ProblemDetail.requestId to match X-Request-Id")
                    .isEqualTo(requestId);
        });
    }
}
