---
name: add-e2e-test
description: >-
  Step-by-step playbook for adding new functional API E2E tests, endpoints,
  DTOs, factories, or onboarding a new target microservice in api-e2e-tests.
  Use whenever adding, updating, or refactoring black-box JUnit 5 E2E tests.
---

# Add or Update a Functional E2E Test

Follow this checklist whenever adding coverage for a new endpoint, business rule, or target microservice.

## 1. Verify the Live / Documented Contract First
- Never guess field names, status codes, or validation constraints.
- If the target service is running locally, inspect its OpenAPI schema first (e.g. `GET http://localhost:8080/v3/api-docs`) for:
  - Required fields and max lengths (e.g. ISO-20022 `endToEndId` max 35 chars).
  - Exact `errorCode` enum values and RFC 7807 `ProblemDetail` fields.
  - Response headers (`X-Request-Id`, `Idempotency-Replayed`).

## 2. Update the Reusable SDK (`src/main`)
Keep `src/main` 100% reporting-agnostic (no Allure or Reporting Labs imports) and Spring/DB-free:
1. **Endpoint constant**: Add the route to `src/main/java/com/pranobkalita/e2e/<service>/client/<Service>Endpoints.java`.
2. **DTO records**:
   - Requests under `.../<service>/model/request/`
   - Responses under `.../<service>/model/response/` — always annotate with `@JsonIgnoreProperties(ignoreUnknown = true)` and use `@JsonAlias` if an endpoint uses alternate field names.
3. **Factory**: Add reusable payload builder methods in `.../<service>/factory/<Service>DataFactory.java` using `IdGenerator` for unique IDs.
4. **Client methods**: Add both a raw `Response` method (for negative/header assertions) and a typed convenience method in `.../<service>/client/<Service>ApiClient.java`, always routing requests through `RequestSpecFactory.defaultSpec()` or `RequestSpecFactory.withRequestId(...)`.

## 3. Write the Self-Documenting E2E Test (`src/test`)
Create or update the test under `src/test/java/com/pranobkalita/e2e/<service>/functional/`:
1. **Extend `BaseE2ETest`** so SLF4J MDC lifecycle logging (`START`/`PASS`/`FAIL`) and Allure HTTP attachments activate automatically.
2. **Class annotations**:
   - `@Epic("<Service Name>")`
   - `@Feature("<Domain Capability>")`
   - `@Tag(TestTags.SMOKE | REGRESSION | NEGATIVE | OBSERVABILITY)`
   - `@DisplayName("...")`
3. **Method annotations**:
   - `@Test`
   - `@Story("<Specific behavior>")`
   - `@Severity(SeverityLevel.BLOCKER | CRITICAL | NORMAL | MINOR)`
   - `@DisplayName("...")`
   - `@Description("Given ..., when ..., then ...")` explaining what is tested and what outcome is expected.
4. **Structured Steps & Parameters**:
   - Record key inputs and expected outcomes with `StepLogger.param("key", value)`.
   - Wrap logical Given / When / Then phases in `StepLogger.step("...", () -> ...)` so HTTP attachments nest under their step in Allure and emit `STEP:` lines in SLF4J logs.
5. **Descriptive Assertions**:
   - Always include plain-English AssertJ `.as("Expected ...")` failure messages.
   - Never use `Thread.sleep()`; use `RetryUtils.pollUntil(...)` if polling is required.
   - Never use `System.out.println` or REST Assured `.log().all()`.

## 4. Verify Before Finishing
```bash
mvn -B package -DskipTests
mvn -B clean test allure:report
```
- Confirm `reporting-labs.history.json` is not created at the repo root.
- If you added a new service, env var, or JUnit tag, update `README.md` in the same change.
