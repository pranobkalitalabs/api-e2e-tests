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

import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.global;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static io.gatling.javaapi.core.CoreDsl.rampUsers;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.http.HttpDsl.header;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * Load simulation exercising authenticated transfers, idempotency replays, journal entry reads,
 * and account balance reads with configurable SLA assertions.
 */
public class TransferLoadSimulation extends Simulation {

    private static final Logger log = LoggerFactory.getLogger(TransferLoadSimulation.class);
    private static final long INITIAL_ACCOUNT_BALANCE_MINOR = 1_000_000_000L;
    private static final long TRANSFER_AMOUNT_MINOR = 100L;

    private record AccountPair(UUID sourceId, UUID destinationId) {
    }

    private final List<AccountPair> accountPairs = new CopyOnWriteArrayList<>();
    private final AtomicReference<String> bearerHeader = new AtomicReference<>();
    private final AtomicInteger pairCursor = new AtomicInteger(0);

    private final int loadUsers = Math.max(TestConfig.loadUsers(), 1);
    private final int loadDurationSeconds = Math.max(TestConfig.loadDurationSeconds(), 1);
    private final int p95SlaMs = TestConfig.loadP95SlaMs();
    private final double maxFailurePercent = TestConfig.loadMaxFailurePercent();

    private final HttpProtocolBuilder httpProtocol = http
            .baseUrl(TestConfig.baseUrl())
            .acceptHeader("application/json")
            .contentTypeHeader("application/json");

    private final Iterator<Map<String, Object>> transferFeeder = Stream.generate((Supplier<Map<String, Object>>) () -> {
        AccountPair pair = accountPairs.get(Math.floorMod(pairCursor.getAndIncrement(), accountPairs.size()));
        return Map.of(
                "authHeader", bearerHeader.get(),
                "sourceAccountId", pair.sourceId().toString(),
                "destinationAccountId", pair.destinationId().toString(),
                "idempotencyKey", IdGenerator.idempotencyKey("load-xfer"),
                "endToEndId", IdGenerator.endToEndId("load"),
                "amountMinor", TRANSFER_AMOUNT_MINOR,
                "reqId1", IdGenerator.requestId("load-t1"),
                "reqId2", IdGenerator.requestId("load-t2"),
                "reqId3", IdGenerator.requestId("load-je"),
                "reqId4", IdGenerator.requestId("load-acc")
        );
    }).iterator();

    private static final String TRANSFER_PAYLOAD = """
            {
              "endToEndId": "#{endToEndId}",
              "sourceAccountId": "#{sourceAccountId}",
              "destinationAccountId": "#{destinationAccountId}",
              "amountMinor": #{amountMinor},
              "currency": "USD",
              "description": "Gatling load transfer"
            }
            """;

    private final ScenarioBuilder transferJourney = scenario("Ledger Transfer, Replay & Read Load")
            .feed(transferFeeder)
            .exec(
                    http("POST /v1/transfers (new)")
                            .post(LedgerEndpoints.TRANSFERS)
                            .header("Authorization", "#{authHeader}")
                            .header(LedgerApiClient.IDEMPOTENCY_KEY_HEADER, "#{idempotencyKey}")
                            .header(RequestSpecFactory.REQUEST_ID_HEADER, "#{reqId1}")
                            .body(StringBody(TRANSFER_PAYLOAD))
                            .check(status().is(201))
                            .check(jsonPath("$.status").is("POSTED"))
                            .check(jsonPath("$.journalEntryId").saveAs("journalEntryId"))
            )
            .exec(
                    http("POST /v1/transfers (idempotent replay)")
                            .post(LedgerEndpoints.TRANSFERS)
                            .header("Authorization", "#{authHeader}")
                            .header(LedgerApiClient.IDEMPOTENCY_KEY_HEADER, "#{idempotencyKey}")
                            .header(RequestSpecFactory.REQUEST_ID_HEADER, "#{reqId2}")
                            .body(StringBody(TRANSFER_PAYLOAD))
                            .check(status().is(201))
                            .check(header(LedgerApiClient.IDEMPOTENCY_REPLAYED_HEADER).is("true"))
                            .check(jsonPath("$.journalEntryId").isEL("#{journalEntryId}"))
            )
            .exec(
                    http("GET /v1/journal-entries/{id}")
                            .get("/v1/journal-entries/#{journalEntryId}")
                            .header("Authorization", "#{authHeader}")
                            .header(RequestSpecFactory.REQUEST_ID_HEADER, "#{reqId3}")
                            .check(status().is(200))
                            .check(jsonPath("$.status").is("POSTED"))
            )
            .exec(
                    http("GET /v1/accounts/{id}")
                            .get("/v1/accounts/#{sourceAccountId}")
                            .header("Authorization", "#{authHeader}")
                            .header(RequestSpecFactory.REQUEST_ID_HEADER, "#{reqId4}")
                            .check(status().is(200))
                            .check(jsonPath("$.status").is("ACTIVE"))
            );

    public TransferLoadSimulation() {
        setUp(
                transferJourney.injectOpen(
                        rampUsers(loadUsers).during(Duration.ofSeconds(loadDurationSeconds))
                )
        )
                .protocols(httpProtocol)
                .assertions(
                        global().failedRequests().percent().lte(maxFailurePercent),
                        global().responseTime().percentile(95.0).lt(p95SlaMs)
                );
    }

    @Override
    public void before() {
        LedgerApiClient root = new LedgerApiClient();
        AuthResponse auth = root.register(LedgerDataFactory.registerUser("load-xfer", "Transfer Load User"));
        bearerHeader.set("Bearer " + auth.accessToken());
        LedgerApiClient client = root.authenticatedAs(auth.accessToken());

        int pairCount = Math.min(Math.max(loadUsers, 4), 20);
        log.info("Seeding {} funded account pairs for TransferLoadSimulation (users={}, duration={}s, p95Sla={}ms)",
                pairCount, loadUsers, loadDurationSeconds, p95SlaMs);
        for (int i = 0; i < pairCount; i++) {
            AccountResponse source = client.createAccount("USD", INITIAL_ACCOUNT_BALANCE_MINOR, "load-src-" + i);
            AccountResponse destination = client.createAccount("USD", 0L, "load-dst-" + i);
            accountPairs.add(new AccountPair(source.id(), destination.id()));
        }
    }
}
