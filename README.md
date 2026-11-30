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

[Testing](docs/TESTING.md) covers focused and release-specific integration
commands, integration context groups, functional and smoke runners, database
verification, Jenkins reports and Zephyr. See [Database Migrations](docs/DATABASE_MIGRATIONS.md) and
[OpenAPI Guidelines](docs/OPENAPI_GUIDELINES.md) before changing those contracts.

## Engineering guidance

Use [AGENTS.md](AGENTS.md) for repository safeguards and task routing. The
guides cover [implementation](docs/REPO_GUIDELINES.md),
[contribution](docs/CONTRIBUTING.md) and [review](docs/CODE_REVIEW_GUIDELINES.md).
Apply the [Common Definition of Done](docs/COMMON_DEFINITION_OF_DONE.md) to
every change, together with the applicable
[Backend](docs/BACKEND_DEFINITION_OF_DONE.md) and
[Database](docs/DATABASE_DEFINITION_OF_DONE.md) supplements.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
