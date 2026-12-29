# AGENTS.md

Mandatory engineering rules for coding agents working in `api-e2e-tests`. Keep this file focused on non-negotiable invariants; put step-by-step authoring/runbook procedures in dedicated skill files.

## 1. Architectural Boundaries
1. **100% Black-Box HTTP Only**: Never add Spring, JPA, JDBC, Hibernate, or direct database dependencies or imports. Every assertion must go through public HTTP endpoints.
2. **Strict `src/main` vs `src/test` Separation (Reusable SDK Layout)**:
   - `src/main/java/com/pranobkalita/e2e/core/{config,http,model,util}`: Service-agnostic framework primitives (configs, REST Assured specs/filters, JSON mapper, RFC 7807 models, ID & retry utilities).
   - `src/main/java/com/pranobkalita/e2e/<service>/{client,model/{request,response},factory}`: Packageable HTTP clients, endpoint constants, DTO records, and payload factories for each target service.
   - `src/test/java/com/pranobkalita/e2e/runner`: JUnit 5 base test classes, extensions, `StepLogger`, tag constants, and `@Suite` runners.
   - `src/test/java/com/pranobkalita/e2e/<service>/{functional,load}`: Executable JUnit 5 E2E tests and Gatling simulations only. Never place reusable clients, models, or utilities under `src/test`.
3. **Environment Agnostic**: All target URLs, environment profiles, log levels, load parameters, and timeouts must be driven by `TestConfig` (system properties or environment variables with local defaults). Never hardcode environment URLs, tokens, or secrets.
4. **Test Isolation**: Every test and simulation must generate unique identifiers via `IdGenerator` (`UUID`, ISO-20022 `endToEndId <= 35` chars, `externalRef`, `Idempotency-Key`) so suites are safe to re-run against persistent dev/staging environments without cross-test interference.
5. **No Raw `Thread.sleep`**: Never call `Thread.sleep()` directly in tests. Use `RetryUtils.pollUntil(...)` for bounded polling of eventually consistent operations.
6. **JUnit Tagging Discipline**: Tag every functional E2E test class or method using constants from `TestTags` (`SMOKE`, `REGRESSION`, `NEGATIVE`, `OBSERVABILITY`). Keep `SMOKE` fast (< 10s).

## 2. Mandatory Logging Rules
- **SLF4J + Logback Only**: Use `org.slf4j.Logger` (`LoggerFactory.getLogger(...)`) everywhere. `System.out.println`, `System.err.println`, `Throwable.printStackTrace()`, and REST Assured `.log().all()` are strictly forbidden.
- **MDC Correlation**: Every outbound request must flow through `RequestSpecFactory` so `CorrelationIdFilter` binds `X-Request-Id` into SLF4J `MDC` and `HttpLoggingFilter` logs one-line summaries at `INFO` and redacted details at `DEBUG` / `5xx`.
- **Secret Redaction**: Never log raw `Authorization`, `X-Api-Key`, `Cookie`, or `Set-Cookie` headers or credentials.
- **Test Lifecycle Logging**: Every functional E2E test class must extend `BaseE2ETest` so `TestLoggingExtension` logs `START` / `PASS` / `FAIL` with elapsed duration and `testName` in MDC.

## 3. Mandatory Reporting & Self-Documenting Test Rules
- **Keep `src/main` Reporting-Agnostic**: Never add Allure or Reporting Labs dependencies or imports to `src/main`. Register test-time HTTP attachment filters through `RequestSpecFactory.registerGlobalFilter(...)` in `BaseE2ETest`.
- **Explicit Test Specifications**: Every functional E2E test class must declare `@Epic` and `@Feature`, and every `@Test` method must declare `@DisplayName`, `@Story`, `@Severity`, and a Given/When/Then `@Description` stating what is being tested and what outcome is expected.
- **Structured Business Steps & Parameters**: Wrap logical Given/When/Then phases in `StepLogger.step(...)` so HTTP request/response attachments nest under their business step in Allure and emit `STEP:` lines in SLF4J logs. Record key inputs and expected outcomes with `StepLogger.param(...)`.
- **Descriptive Assertions**: Always include plain-English AssertJ `.as("Expected ...")` failure messages on assertions so Allure and Reporting Labs clearly explain what failed and why.
- **No Unwanted Root Artifacts**: Keep `reporting-labs.history.enabled=false` in `reporting-labs.properties` and ensure all generated reports/logs stay strictly under `target/`.

## 4. Verification, CI & Docs Rules
- **Compile, Package & Verify Before Finishing**: Always run `mvn -B test-compile` (and `mvn -B package -DskipTests` whenever `src/main` changes). When a local target API is reachable at `BASE_URL`, run `mvn -B clean test allure:report` and a quick Gatling smoke run to verify end-to-end behavior.
- **Contract Alignment**: Keep DTO records (`@JsonIgnoreProperties(ignoreUnknown = true)`) and assertions aligned with the target service's documented OpenAPI / HTTP contract.
- **Minimal, Separated CI Workflows**: Keep `.github/workflows/ci.yml` lightweight for `push`/`pull_request` build and packaging checks, and `.github/workflows/e2e-gate.yml` for live-environment `workflow_dispatch`/`workflow_call` promotion gates. Never hardcode environment URLs or secrets in YAML or `Dockerfile`.
- **Keep Docs in Sync**: Whenever you add or change packages, env vars, JUnit tags/suites, reports, Docker usage, Gatling simulations, or workflow inputs, update `README.md` in the same change.
