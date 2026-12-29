---
name: run-and-triage
description: >-
  Runbook for executing functional E2E suites, smoke gates, Gatling load runs,
  Dockerized runs, and triaging failures using Allure, Reporting Labs, and
  MDC-correlated logs in api-e2e-tests.
---

# Run & Triage E2E and Load Suites

## 1. Pre-Flight Target Check
Verify the target service is reachable before running live suites:
```bash
curl -sS -i --max-time 5 "${BASE_URL:-http://localhost:8080}/actuator/health"
```

## 2. Standard Execution Commands
- **Compile & package reusable SDK JAR (no live API needed)**:
  ```bash
  mvn -B clean test-compile package -DskipTests
  ```
- **Fast smoke gate (< 10s)**:
  ```bash
  BASE_URL=http://localhost:8080 mvn -B test -Dgroups=smoke
  ```
- **Full functional E2E + single-file Allure & Reporting Labs reports**:
  ```bash
  BASE_URL=http://localhost:8080 mvn -B clean test allure:report
  ```
- **Verbose HTTP request/response debug run (redacted headers + bodies)**:
  ```bash
  LOG_LEVEL=DEBUG BASE_URL=http://localhost:8080 mvn -B test
  ```
- **Gatling load & contention suite**:
  ```bash
  BASE_URL=http://localhost:8080 LOAD_USERS=10 LOAD_DURATION_SECONDS=15 mvn -B gatling:test
  ```
- **Dockerized run (VPC / GKE / Cloud Run / zero-setup local)**:
  ```bash
  docker build -t api-e2e-tests .
  docker run --rm -e BASE_URL=http://host.docker.internal:8080 -v "$(pwd)/reports:/app/target" api-e2e-tests
  ```

## 3. Where to Inspect Reports & Logs
- **Reporting Labs (single-file HTML + PDF)**: `target/reporting-labs/index.html` and `target/reporting-labs/report.pdf`
- **Allure (single-file HTML)**: `target/allure-report/index.html` (or `mvn allure:serve`)
- **Gatling HTML**: `target/gatling/<simulation>/index.html`
- **Structured MDC Logs**: `target/logs/e2e-test.log`

## 4. Failure Triage Checklist
1. **Find the failing step & `requestId`**: Check `target/logs/e2e-test.log` (each line includes `[<TestClass#method>] [<requestId>]`) or open the failing step in Allure / Reporting Labs.
2. **Correlate with server logs**: Search the target service logs for that exact `X-Request-Id` (`requestId`) to see the server-side exception or validation message.
3. **Contract drift check**: Compare `400`/`422` failures against the target's `/v3/api-docs` OpenAPI schema before modifying test assertions.
4. **Re-run isolated test**:
   ```bash
   LOG_LEVEL=DEBUG mvn -B test -Dtest=LedgerJourneyE2ETest#fullMoneyLifecycleJourney
   ```
