# api-e2e-tests

Production-style, **100% black-box** HTTP API E2E framework, reusable service SDKs, and Gatling load-testing suite targeting `ledger-api` (and structured to scale to additional microservices). Designed both to be **packaged as a shareable JAR** (`src/main`) and executed as a reusable **CI/CD Dev → Prod promotion gate** (`src/test`) against any deployed `BASE_URL`.

## Tech Stack
- **Java 21** & **Maven**
- **SLF4J + Logback** (structured MDC-correlated console + file logging with secret redaction)
- **JUnit 5 + JUnit Platform Suites** + **REST Assured 6.0.0** + **AssertJ** (functional E2E suites)
- **Gatling Java DSL** (`gatling-maven-plugin`) (load & concurrency simulations with SLA assertions)
- Zero Spring, JPA, or database imports — strictly HTTP.

## Project Layout
```text
src/
├── main/                                        # Reusable, packageable framework & service SDKs
│   ├── java/com/pranobkalita/e2e/
│   │   ├── core/
│   │   │   ├── config/                          # TestConfig, EnvironmentProfile
│   │   │   ├── http/                            # RequestSpecFactory, CorrelationIdFilter, HttpLoggingFilter, JsonMapperFactory
│   │   │   ├── model/                           # Shared ProblemDetailResponse (RFC 7807)
│   │   │   └── util/                            # IdGenerator (ISO-20022 safe), RetryUtils
│   │   └── ledger/
│   │       ├── client/                          # LedgerApiClient, LedgerEndpoints
│   │       ├── factory/                         # LedgerDataFactory
│   │       └── model/
│   │           ├── request/                     # Request record DTOs
│   │           └── response/                    # Response record DTOs
│   └── resources/
│       └── logback.xml                          # MDC-aware console + target/logs/e2e-test.log appender
└── test/                                        # Executable tests, suites, runners & Gatling simulations
    ├── java/com/pranobkalita/e2e/
    │   ├── runner/                              # BaseE2ETest, TestLoggingExtension, TestTags, SmokeTestSuite, FullRegressionSuite
    │   └── ledger/
    │       ├── functional/                      # HealthAndObservability, AuthAndOwnership (S01-S03 + AUTH-07/08), AccountLifecycle (ACC-01..08), TransferRules (S04-S09 + P2P + CoP), IdempotencyAndConcurrency (S10-S12 + PERF-01/02), StatementAndReversal (S13-S14), NotificationsInbox (INBOX-01)
    │       └── load/                            # TransferLoadSimulation, HotAccountContentionSimulation
    └── resources/
        └── junit-platform.properties
```

## Configuration (Environment Variables)
All variables can be passed via environment variables or `-D<NAME>=<value>` JVM system properties (system properties take precedence):

| Variable | Default | Description |
| :--- | :--- | :--- |
| `TEST_ENV` | `LOCAL` | Environment profile (`LOCAL`, `DEV`, `STAGING`, `PROD`) |
| `BASE_URL` | `http://localhost:8080` | Target API base URL (trailing slash optional) |
| `LOG_LEVEL` | `INFO` | SLF4J log level for `com.pranobkalita.e2e` (`INFO`, `DEBUG`, `WARN`) |
| `LOG_HTTP_BODIES` | `false` | Force logging redacted HTTP headers/bodies at `DEBUG` |
| `LOAD_USERS` | `10` | Virtual users for Gatling simulations |
| `LOAD_DURATION_SECONDS` | `30` | Ramp duration (seconds) for `TransferLoadSimulation` |
| `LOAD_P95_SLA_MS` | `500` | Max p95 response time (ms) SLA assertion |
| `LOAD_MAX_FAILURE_PERCENT` | `0.0` | Max allowed failed request percentage |
| `CONNECT_TIMEOUT_MS` | `5000` | HTTP connection timeout (ms) |
| `SOCKET_TIMEOUT_MS` | `15000` | HTTP socket/read timeout (ms) |

## Running Locally

### 1. Compile & Package Reusable SDK JAR
```bash
mvn -B package -DskipTests
```

### 2. Functional E2E Suite
Run all functional E2E tests:
```bash
BASE_URL=http://localhost:8080 mvn -B test
```

Run only fast smoke tests (by JUnit tag or `@Suite`):
```bash
BASE_URL=http://localhost:8080 mvn -B test -Dgroups=smoke
# or
BASE_URL=http://localhost:8080 mvn -B test -Dtest=SmokeTestSuite
```

Run with verbose HTTP request/response debug logging:
```bash
LOG_LEVEL=DEBUG BASE_URL=http://localhost:8080 mvn -B test
```

### 3. Gatling Load & Concurrency Suite
Run all simulations:
```bash
BASE_URL=http://localhost:8080 LOAD_USERS=10 LOAD_DURATION_SECONDS=15 mvn -B gatling:test
```

Run a single simulation:
```bash
BASE_URL=http://localhost:8080 LOAD_USERS=5 LOAD_DURATION_SECONDS=10 \
  mvn -B gatling:test -Dgatling.simulationClass=com.pranobkalita.e2e.ledger.load.TransferLoadSimulation
```

Run only the hot-account contention simulation:
```bash
BASE_URL=http://localhost:8080 LOAD_USERS=20 \
  mvn -B gatling:test -Dgatling.simulationClass=com.pranobkalita.e2e.ledger.load.HotAccountContentionSimulation
```

### 4. Running in Docker (Local, Docker Compose, GKE / Cloud Run Jobs)
Build the image (pre-caches Maven dependencies and pre-compiles classes):
```bash
docker build -t api-e2e-tests .
```

Run functional E2E tests + generate Allure & Reporting Labs reports into local `./reports`:
```bash
docker run --rm \
  -e BASE_URL=http://host.docker.internal:8080 \
  -v "$(pwd)/reports:/app/target" \
  api-e2e-tests
```

Run only smoke tests or Gatling simulations in Docker:
```bash
docker run --rm -e BASE_URL=http://host.docker.internal:8080 api-e2e-tests mvn -B test -Dgroups=smoke
docker run --rm -e BASE_URL=http://host.docker.internal:8080 -e LOAD_USERS=10 -v "$(pwd)/reports:/app/target" api-e2e-tests mvn -B gatling:test
```

### Reports & Logs

| Report | Output Path | How to Generate / Open |
| :--- | :--- | :--- |
| **Reporting Labs** (HTML + PDF) | `target/reporting-labs/index.html` & `target/reporting-labs/report.pdf` | Generated automatically on every `mvn -B test` run. Single-file HTML + print-ready PDF with JUnit 5 results and REST Assured API logs — open directly in any browser (no server required). |
| **Allure Report** (Single-File HTML) | `target/allure-report/index.html` | Run `mvn -B test allure:report` (configured with `<singleFile>true</singleFile>` so `index.html` opens directly in any browser without CORS issues, with embedded HTTP request/response attachments and environment metadata). Use `mvn allure:serve` for live local serving. |
| **Gatling Load Reports** | `target/gatling/<simulation>/index.html` | Generated automatically on `mvn -B gatling:test`. |
| **Surefire XML/TXT Reports** | `target/surefire-reports/` | Generated automatically on `mvn -B test`. |
| **Structured E2E Logs** | `target/logs/e2e-test.log` | SLF4J + Logback output correlated with `testName` and `requestId` MDC fields. |

## CI/CD & GitHub Actions

This repository uses two minimal, single-purpose workflows under `.github/workflows/`:

| Workflow | Trigger | Purpose |
| :--- | :--- | :--- |
| [ci.yml](.github/workflows/ci.yml) | `push` & `pull_request` to `main` | Verifies Java 21 compilation (`src/main` + `src/test` + Gatling) and packages the reusable SDK JAR (`mvn -B clean test-compile package -DskipTests`). |
| [e2e-gate.yml](.github/workflows/e2e-gate.yml) | `workflow_dispatch` & `workflow_call` | Runs functional E2E tests (`mvn -B test`) and optional Gatling simulations (`mvn -B gatling:test`) against a live `base_url`, uploading Surefire reports, logs (`target/logs`), and Gatling HTML reports as artifacts. |

### Manual Run (GitHub Actions UI)
Open **Actions → E2E & Load Promotion Gate → Run workflow**, and provide `base_url` (plus optional `run_load_tests` and `load_users`).

### Reusable Promotion Gate (`workflow_call`)
Invoke from a service repository's deployment workflow after deploying to dev/staging:

```yaml
jobs:
  e2e-gate:
    uses: pranobkalitalabs/api-e2e-tests/.github/workflows/e2e-gate.yml@main
    with:
      base_url: https://ledger-dev.example.com
      run_load_tests: true
      load_users: 10
```
