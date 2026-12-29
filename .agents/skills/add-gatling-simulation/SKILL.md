---
name: add-gatling-simulation
description: >-
  Step-by-step playbook for adding or tuning Gatling Java DSL load and
  concurrency stress simulations in api-e2e-tests. Use whenever creating or
  modifying *Simulation.java classes.
---

# Add or Update a Gatling Load / Concurrency Simulation

## 1. Placement & Naming
- Place simulations under `src/test/java/com/pranobkalita/e2e/<service>/load/` and name the class `*Simulation.java` (Surefire automatically excludes `*Simulation.java`; `gatling-maven-plugin` automatically discovers and runs them).

## 2. Config & Isolation Rules
- Drive all load parameters from `TestConfig`:
  - `TestConfig.baseUrl()`
  - `TestConfig.loadUsers()`
  - `TestConfig.loadDurationSeconds()`
  - `TestConfig.loadP95SlaMs()`
  - `TestConfig.loadMaxFailurePercent()`
- Use `LedgerEndpoints` (or `<Service>Endpoints`) for paths and `IdGenerator` for every `idempotencyKey`, `endToEndId` (ISO-20022 `<= 35` chars), and `X-Request-Id`.
- Use SLF4J (`LoggerFactory.getLogger(...)`) for setup/teardown summaries — never `System.out.println`.

## 3. Gatling Lifecycle Pitfalls to Avoid
- **Constructor runs BEFORE `before()`**: Never capture IDs seeded in `before()` as constructor-time strings. Store seeded entities in `CopyOnWriteArrayList` or `AtomicReference`, and read them lazily inside a `Stream.generate(...)` feeder during scenario execution.
- **Session EL comparisons**: To compare a JSON/header value against a Gatling session variable, use `.isEL("#{varName}")` — `.is("#{varName}")` compares against the literal string `"#{varName}"`.
- **Contention / concurrency invariants**:
  - For hot-resource contention tests, check only valid business statuses (e.g. `status().in(201, 422)`), enforce `global().failedRequests().percent().is(0.0)` so any `5xx`/deadlock fails immediately, and assert exact accounting invariants (conservation of funds, non-negative balances) in `after()` throwing `AssertionError` on mismatch.

## 4. Verify Locally
Run a quick smoke load against a reachable `BASE_URL`:
```bash
LOAD_USERS=6 LOAD_DURATION_SECONDS=5 \
  mvn -B gatling:test -Dgatling.simulationClass=com.pranobkalita.e2e.<service>.load.<MySimulation>
```
- Confirm `0%` failed requests, SLA assertions pass, and HTML report generates under `target/gatling/`.
- Update `README.md` if you add new env vars or simulation documentation.
