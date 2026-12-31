package com.pranobkalita.e2e.ledger.load;

import com.pranobkalita.e2e.core.config.TestConfig;
import com.pranobkalita.e2e.core.http.RequestSpecFactory;
import com.pranobkalita.e2e.core.util.IdGenerator;
import com.pranobkalita.e2e.ledger.client.LedgerApiClient;
import com.pranobkalita.e2e.ledger.client.LedgerEndpoints;
import com.pranobkalita.e2e.ledger.factory.LedgerDataFactory;
import com.pranobkalita.e2e.ledger.model.response.AccountResponse;
import com.pranobkalita.e2e.ledger.model.response.AuthResponse;
import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.atOnceUsers;
import static io.gatling.javaapi.core.CoreDsl.global;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * Concurrency stress simulation firing simultaneous authenticated debits against a single
 * hot treasury account. Verifies:
 * <ul>
 *     <li>Only HTTP 201 (posted) or 422 (insufficient funds) responses — zero 5xx / deadlocks</li>
 *     <li>Exact conservation of funds and non-negative final treasury balance in {@link #after()}</li>
 * </ul>
 */
public class HotAccountContentionSimulation extends Simulation {

    private static final Logger log = LoggerFactory.getLogger(HotAccountContentionSimulation.class);
    private static final long TRANSFER_AMOUNT_MINOR = 1_000L;

    private final int concurrentUsers = Math.max(TestConfig.loadUsers(), 2);
    private final long initialTreasuryBalanceMinor = (concurrentUsers / 2L) * TRANSFER_AMOUNT_MINOR;

    private final AtomicReference<String> accessToken = new AtomicReference<>();
    private final AtomicReference<UUID> treasuryAccountId = new AtomicReference<>();
    private final AtomicReference<UUID> sinkAccountId = new AtomicReference<>();
    private final AtomicInteger succeededTransfers = new AtomicInteger(0);
    private final AtomicInteger rejectedTransfers = new AtomicInteger(0);

    private final HttpProtocolBuilder httpProtocol = http
            .baseUrl(TestConfig.baseUrl())
            .acceptHeader("application/json")
            .contentTypeHeader("application/json");

    private final Iterator<Map<String, Object>> contentionFeeder = Stream.generate((Supplier<Map<String, Object>>) () -> Map.of(
            "authHeader", "Bearer " + accessToken.get(),
            "sourceAccountId", treasuryAccountId.get().toString(),
            "destinationAccountId", sinkAccountId.get().toString(),
            "idempotencyKey", IdGenerator.idempotencyKey("hot-xfer"),
            "endToEndId", IdGenerator.endToEndId("hot"),
            "requestId", IdGenerator.requestId("hot"),
            "amountMinor", TRANSFER_AMOUNT_MINOR
    )).iterator();

    private static final String CONTENTION_PAYLOAD = """
            {
              "endToEndId": "#{endToEndId}",
              "sourceAccountId": "#{sourceAccountId}",
              "destinationAccountId": "#{destinationAccountId}",
              "amountMinor": #{amountMinor},
              "currency": "USD",
              "description": "Hot treasury account contention debit"
            }
            """;

    private final ScenarioBuilder hotAccountContention = scenario("Hot Account Concurrent Debits")
            .feed(contentionFeeder)
            .exec(
                    http("POST /v1/transfers (hot treasury debit)")
                            .post(LedgerEndpoints.TRANSFERS)
                            .header("Authorization", "#{authHeader}")
                            .header(LedgerApiClient.IDEMPOTENCY_KEY_HEADER, "#{idempotencyKey}")
                            .header(RequestSpecFactory.REQUEST_ID_HEADER, "#{requestId}")
                            .body(StringBody(CONTENTION_PAYLOAD))
                            .check(status().in(201, 422).saveAs("httpStatus"))
            )
            .exec(session -> {
                Integer httpStatus = session.get("httpStatus");
                if (httpStatus != null) {
                    if (httpStatus == 201) {
                        succeededTransfers.incrementAndGet();
                    } else if (httpStatus == 422) {
                        rejectedTransfers.incrementAndGet();
                    }
                }
                return session;
            });

    public HotAccountContentionSimulation() {
        setUp(
                hotAccountContention.injectOpen(atOnceUsers(concurrentUsers))
        )
                .protocols(httpProtocol)
                .assertions(
                        global().failedRequests().percent().is(0.0)
                );
    }

    @Override
    public void before() {
        LedgerApiClient root = new LedgerApiClient();
        AuthResponse auth = root.register(LedgerDataFactory.registerUser("load-hot", "Hot Account Load User"));
        accessToken.set(auth.accessToken());
        LedgerApiClient client = root.authenticatedAs(auth.accessToken());

        AccountResponse treasury = client.createAccount("USD", initialTreasuryBalanceMinor, "hot-treasury");
        AccountResponse sink = client.createAccount("USD", 0L, "hot-sink");
        treasuryAccountId.set(treasury.id());
        sinkAccountId.set(sink.id());
        log.info("Seeded hot treasury account={} (initialBalance={}) and sink={} for {} concurrent users",
                treasury.id(), initialTreasuryBalanceMinor, sink.id(), concurrentUsers);
    }

    @Override
    public void after() {
        LedgerApiClient client = new LedgerApiClient(accessToken.get());
        AccountResponse treasuryAfter = client.getAccount(treasuryAccountId.get());
        AccountResponse sinkAfter = client.getAccount(sinkAccountId.get());

        long expectedTreasuryBalance = initialTreasuryBalanceMinor - (succeededTransfers.get() * TRANSFER_AMOUNT_MINOR);
        long expectedSinkBalance = succeededTransfers.get() * TRANSFER_AMOUNT_MINOR;

        log.info("Hot contention invariants: succeeded={} rejected={} treasuryFinal={} sinkFinal={}",
                succeededTransfers.get(), rejectedTransfers.get(),
                treasuryAfter.balanceMinor(), sinkAfter.balanceMinor());

        if (treasuryAfter.balanceMinor() < 0) {
            throw new AssertionError("Hot treasury account overdrawn! Final balance=" + treasuryAfter.balanceMinor());
        }
        if (treasuryAfter.balanceMinor() != expectedTreasuryBalance) {
            throw new AssertionError(String.format(
                    "Treasury balance mismatch! expected=%d actual=%d (initial=%d, succeeded=%d, rejected=%d)",
                    expectedTreasuryBalance,
                    treasuryAfter.balanceMinor(),
                    initialTreasuryBalanceMinor,
                    succeededTransfers.get(),
                    rejectedTransfers.get()
            ));
        }
        if (sinkAfter.balanceMinor() != expectedSinkBalance) {
            throw new AssertionError(String.format(
                    "Sink balance mismatch! expected=%d actual=%d (succeeded=%d)",
                    expectedSinkBalance,
                    sinkAfter.balanceMinor(),
                    succeededTransfers.get()
            ));
        }
    }
}
