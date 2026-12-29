# AGENTS.md

Guidelines and mandatory rules for coding agents working in `api-e2e-tests`.

## Architectural Rules
1. **100% Black-Box HTTP Only**: Never add Spring, JPA, JDBC, Hibernate, or direct database dependencies or imports. Every assertion must go through public HTTP endpoints.
2. **Strict `src/main` vs `src/test` Separation (Reusable Library Layout)**:
   - `src/main/java/com/pranobkalita/e2e/core/{config,http,model,util}`: Reusable, service-agnostic framework primitives (configs, REST Assured specs/filters, JSON mapper, RFC 7807 models, ID & retry utilities).
   - `src/main/java/com/pranobkalita/e2e/<service>/{client,model/{request,response},factory}`: Reusable, packageable HTTP clients, endpoint constants, DTO records, and payload factories for each target service.
   - `src/test/java/com/pranobkalita/e2e/runner`: JUnit 5 base test classes, extensions, tag constants, and `@Suite` runners.
   - `src/test/java/com/pranobkalita/e2e/<service>/{functional,load}`: Executable JUnit 5 E2E tests and Gatling simulations only. Never put reusable clients, models, or utilities under `src/test`.
3. **Environment Agnostic**: All target URLs, environment profiles, log levels, load parameters, and timeouts must be driven by `TestConfig` (system properties or environment variables with sensible local defaults). Never hardcode environment URLs or secrets.
4. **Test Isolation**: Every test and simulation must generate unique identifiers via `IdGenerator` (`UUID`, ISO-20022 `endToEndId <= 35` chars, `externalRef`, `Idempotency-Key`) so suites are safe to re-run against persistent dev/staging environments without cross-test interference.
5. **No Raw `Thread.sleep`**: Never use `Thread.sleep()` directly in tests. Use `RetryUtils.pollUntil(...)` for bounded polling of eventually consistent operations.

## Mandatory Logging Rules
- **SLF4J + Logback Only**: Use `org.slf4j.Logger` (`LoggerFactory.getLogger(...)`) everywhere. `System.out.println`, `System.err.println`, `Throwable.printStackTrace()`, and REST Assured `.log().all()` are strictly forbidden.
- **MDC Correlation**: Every outbound request must flow through `RequestSpecFactory` so `CorrelationIdFilter` binds `X-Request-Id` into SLF4J `MDC` and `HttpLoggingFilter` logs structured one-line summaries at `INFO` and full redacted details at `DEBUG` / `5xx`.
- **Secret Redaction**: Never log raw `Authorization`, `X-Api-Key`, `Cookie`, or `Set-Cookie` headers or credentials.
- **Test Lifecycle Logging**: All functional E2E test classes must extend `BaseE2ETest` so `TestLoggingExtension` logs `START` / `PASS` / `FAIL` with elapsed time and `testName` in MDC.

## Mandatory Verification, CI & Docs Rules
- **Compile, Package & Test Before Finishing**: Always run `mvn -B test-compile` (and `mvn -B package -DskipTests` when `src/main` changes) after code changes. When a local target API is reachable at `BASE_URL`, run `mvn -B test` and a quick Gatling smoke run to verify end-to-end behavior.
- **No Unverified Contract Assumptions**: Keep DTO records (`@JsonIgnoreProperties(ignoreUnknown = true)`) and assertions aligned with the target service's documented OpenAPI / HTTP contract.
- **Keep CI Workflows Minimal & Separated**: Keep `.github/workflows/ci.yml` lightweight for `push`/`pull_request` build and packaging checks, and `.github/workflows/e2e-gate.yml` for live-environment `workflow_dispatch`/`workflow_call` promotion gates. Never hardcode environment URLs or secrets in YAML.
- **Keep Docs in Sync**: Whenever you add or change packages, environment variables, JUnit tags/suites, Gatling simulations, or GitHub Actions workflows/inputs, update `README.md` in the same change.
