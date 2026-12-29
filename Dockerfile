# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-21-alpine

WORKDIR /app

# Pre-fetch Maven dependencies & plugins for fast, reproducible CI/VPC execution
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Copy framework, SDK, tests, and Gatling simulations
COPY src ./src

# Pre-compile main SDK and test/simulation classes so container startup is immediate
RUN mvn -B test-compile

# Default environment (override at runtime with -e BASE_URL=...)
ENV TEST_ENV=LOCAL \
    BASE_URL=http://host.docker.internal:8080 \
    LOG_LEVEL=INFO \
    LOAD_USERS=10 \
    LOAD_DURATION_SECONDS=30

# Default command runs functional E2E tests and generates the single-file Allure report.
# Override to run smoke tests or Gatling, e.g.:
#   docker run --rm -e BASE_URL=... api-e2e-tests mvn -B test -Dgroups=smoke
#   docker run --rm -e BASE_URL=... api-e2e-tests mvn -B gatling:test
CMD ["sh", "-c", "mvn -B test; TEST_EXIT=$?; mvn -B allure:report || true; exit $TEST_EXIT"]
