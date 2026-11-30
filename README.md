# Opal Fines Service

[![API Docs](https://img.shields.io/badge/API%20Docs-Fines_Services-e140ad.svg)](https://hmcts.github.io/cnp-api-docs/swagger.html?url=https://hmcts.github.io/cnp-api-docs/specs/opal-fines-service.json)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=uk.gov.hmcts%3Aopal-fines-service&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=uk.gov.hmcts%3Aopal-fines-service)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=uk.gov.hmcts%3Aopal-fines-service&metric=coverage)](https://sonarcloud.io/summary/new_code?id=uk.gov.hmcts%3Aopal-fines-service)

Opal Fines Service is a Java 21 Spring Boot service for managing fines,
accounts, enforcement, and financial operations in Opal and Legacy modes.

## Getting started

Install JDK 21 and Docker with Compose. Use the checked-in Gradle wrapper.
To start the service with development PostgreSQL and Redis containers, run:

```bash
./gradlew bootTestRun
```

Once it starts, verify it from a second terminal with
`curl -fsS http://localhost:4550/health`.

See [Local Development](docs/LOCAL_DEVELOPMENT.md) for existing dependencies,
the shared Opal stack, credentials, emulators and IDE setup. Use locally
running [Swagger UI](http://localhost:4550/swagger-ui/index.html), the
[Bruno collection](bruno/README.md) or the [Postman collections](postman/) for
API checks.

## Building and testing

```bash
./gradlew build
```

Run individual suites for focused feedback.

```bash
./gradlew test
./gradlew integration
./gradlew functional
./gradlew functionalLegacy
./gradlew smoke
```

Functional and smoke tests use `TEST_URL`, which defaults to
`http://localhost:4550`. See [Testing](docs/TESTING.md) for suite requirements,
database verification, integration context groups, Jenkins reports, and Zephyr.

See [Build alerts](docs/BUILD_ALERTS.md) for Jenkins notifications and delivery checks.

## Database migrations

Schema migrations live in `src/main/resources/db/migration/ddl`. Environment
data migrations live under `src/main/resources/db/migration/data`.
`RUN_DB_MIGRATION_ON_STARTUP` controls Flyway application on startup, and
`FLYWAY_LOCATIONS` selects the active migration locations. See
[Database Migrations](docs/DATABASE_MIGRATIONS.md) for naming, PR version
allocation, validation, and recovery.

## OpenAPI

Contracts live under `src/main/resources/openapi`. The build bundles Fines
contracts and generates Spring interfaces and models before compilation. It
also generates the external Feign clients. See [OpenAPI Guidelines](docs/OPENAPI_GUIDELINES.md)
for component naming, source ownership, and verification.

## Development guidance

Use [AGENTS.md](AGENTS.md) for repository safeguards and task routing. The
guides cover [implementation](docs/REPO_GUIDELINES.md),
[contribution](docs/CONTRIBUTING.md) and [review](docs/CODE_REVIEW_GUIDELINES.md).
For changes covered by the [guidance adoption cutoff](AGENTS.md#guidance-adoption-cutoff),
apply the [Common Definition of Done](docs/COMMON_DEFINITION_OF_DONE.md)
together with the applicable
[Backend](docs/BACKEND_DEFINITION_OF_DONE.md) and
[Database](docs/DATABASE_DEFINITION_OF_DONE.md) supplements.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
