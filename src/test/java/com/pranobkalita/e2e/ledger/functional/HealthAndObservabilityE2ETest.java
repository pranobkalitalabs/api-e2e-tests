package com.pranobkalita.e2e.ledger.functional;

import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.model.ProblemDetailResponse;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.runner.BaseE2ETest;
import com.pranobkalita.e2e.runner.TestTags;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag(TestTags.OBSERVABILITY)
@DisplayName("Health, Observability & Request-ID Propagation E2E")
class HealthAndObservabilityE2ETest extends BaseE2ETest {

    private final LedgerApiClient client = new LedgerApiClient();

    @Test
    @Tag(TestTags.SMOKE)
    @DisplayName("GET /actuator/health returns 200 UP and echoes X-Request-Id")
    void healthEndpointIsUpAndEchoesRequestId() {
        String requestId = IdGenerator.requestId("e2e-health");

        Response response = client.getHealth(requestId);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.jsonPath().getString("status")).isEqualTo("UP");
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isEqualTo(requestId);
    }

    @Test
    @Tag(TestTags.SMOKE)
    @DisplayName("GET /actuator/health/readiness returns 200 UP")
    void readinessEndpointIsUp() {
        Response response = client.getReadiness();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.jsonPath().getString("status")).isEqualTo("UP");
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isNotBlank();
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @DisplayName("GET /actuator/prometheus exposes custom ledger metrics")
    void prometheusExposesLedgerMetrics() {
        // Ensure at least one account and transfer have occurred even on a cold-started instance
        AccountResponse src = client.createAccount("USD", 1_000L, "e2e-metrics-src");
        AccountResponse dst = client.createAccount("USD", 0L, "e2e-metrics-dst");
        client.createTransfer(
                IdGenerator.idempotencyKey("metrics"),
                LedgerDataFactory.transfer(src.id(), dst.id(), 100L, "USD", "metrics", "Metric smoke transfer")
        );

        Response response = client.getPrometheusMetrics();

        assertThat(response.statusCode()).isEqualTo(200);
        String body = response.body().asString();
        assertThat(body)
                .contains("ledger_accounts_total")
                .contains("ledger_transfers_posted_total");
    }

    @Test
    @Tag(TestTags.REGRESSION)
    @DisplayName("RFC 7807 ProblemDetail error responses echo X-Request-Id in header and requestId in body")
    void problemDetailPropagatesRequestId() {
        String requestId = IdGenerator.requestId("e2e-404");
        UUID unknownAccountId = UUID.randomUUID();

        Response response = client.getAccountRaw(unknownAccountId, requestId);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.header(RequestSpecFactory.REQUEST_ID_HEADER)).isEqualTo(requestId);

        ProblemDetailResponse problem = response.as(ProblemDetailResponse.class);
        assertThat(problem.status()).isEqualTo(404);
        assertThat(problem.requestId()).isEqualTo(requestId);
    }
}
