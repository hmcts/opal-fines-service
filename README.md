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
This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details

## LJA publication regression

Use the existing service and user service. `TEST_URL` selects Fines (for example the configured PR
service, or `http://localhost:4550`); `OPAL_USER_SERVICE_API_URL` selects token acquisition (normally
`http://localhost:4555`, falling back to `DEV_OPAL_USER_SERVICE_API_URL`). The existing scenario user
helper supplies bearer authentication; never save a token in a fixture.

```bash
./gradlew --no-daemon functional
# Optional narrow selection using the existing tagged runner:
TAGS='@LjaMessageConsumption' ./gradlew --no-daemon functionalOpalTags
# Discovery only, without API calls:
CUCUMBER_EXECUTION_DRY_RUN=true TAGS='@LjaMessageConsumption' ./gradlew --no-daemon functionalOpalTags
```

The four independent cases create an LJA from the JSON fixture, update the LJA created in that
scenario, confirm that a supplied end date is ignored, and reject a request whose name is explicitly
null. They run in the normal Opal selection. Reference Data Message Consumption and the existing
release/auth configuration must be enabled on the selected service. Run serially: absent-key checks
do not reserve keys against another publisher or concurrent job, and the publisher shares a fixed session.
Keep actual deployment URLs, credentials and environment configuration in ignored local files.

Request defaults come from `src/functionalTest/resources/refdata/lja/publication.json`, reloaded for
each publication. Generated identity fields supply a fresh UUID, timestamp, count, initially absent
four-digit code and unique name. The sample identifiers 0401 and 0406 are never allocated. The update
overrides only the name and first Court Address line; the date case overrides the name and end date.
Other fixture values, including the Financial Office Address, remain in the request. GET assertions
compare all ten camelCase fields exposed by the single-record API, using the Court Address.

POST `/testing-support/ref-data/topic` 202 establishes acceptance. Tests poll fresh production GET
`/local-justice-areas/{id}` responses until the unique publication name appears, then assert the complete
exposed contract. Submitted end dates are ignored: GET must include `endDate` with a null value even
when the request contains `2027-03-10`. The date stays in the outgoing request; a stale baseline name
with a null date cannot complete the update. Null-name rejection requires POST 400 and repeated genuine
entity-not-found GET 404 responses over the observation window.

`LJA_PROCESSING_TIMEOUT_SECONDS` defaults to 660, `LJA_POLL_INTERVAL_SECONDS` to 1 and
`LJA_OBSERVATION_SECONDS` to 10 (rejection observation); all must be positive. Rejection observation runs for at least its configured period, with any final in-flight GET bounded by the
normal finite GET timeout. The consumer's default 300-second fixed delay means each create and update may wait for
a separate cycle. These test settings do not change the application's schedule.

The LJA After hook runs before generic cleanup, including on assertion failure. It resolves any pending
publication by observing its exact ID and unique name, confirms ownership, directly DELETEs the
throwaway record through `/testing-support/ref-data/LJA/{id}` with status 204, then confirms genuine
entity-not-found GET 404. It never publishes a restoration. Contract failures, including non-null or
missing end dates, still allow cleanup after positive ownership observation. If accepted or
transport-uncertain work is unresolved, cleanup retains the ID and reports its publication UUID,
requested values and last GET evidence. Investigate unresolved work before retrying. Primary scenario
failures are preserved and cleanup failures attached independently.

| Coverage | API evidence and limits |
| --- | --- |
| AC1 | Fixture-based owned create and complete single-record GET contract |
| AC2 | Same-ID update of scenario-created data, with fresh marker and complete GET contract |
| AC3 (part) | Confirmed end-date-ignore rule; inactive-status rules remain deferred |
| AC4 (part) | Null-name publisher rejection and genuine absence over a bounded window; asynchronous rollback remains deferred |
| AC5–AC8 | Deferred atomicity, retry, DLQ, recovery and toggle controls |

API visibility is the persistence evidence. These scenarios do not verify database rows or broker
completion. Additional publication shapes, consumer failures and replay/idempotency remain outside
this narrowed regression.

Raw results are in `target/zephyr-reports/cucumber-opal.json` (normal),
`target/zephyr-reports/cucumber-opal-tags.json` (tagged), `target/site/serenity` and
`build/test-results/functional/opal` or `opal-tags`. Preserve them before another run overwrites them.
Compilation, helper tests and dry runs do not establish live acceptance; run the tagged suite against
the configured environment and inspect each scenario and its cleanup evidence.

## Prisons publication regression (PO-11091)

Use Java 21, Docker and an existing approved Fines target containing the Prisons APIs and reference-data
handler. `TEST_URL` defaults to `http://localhost:4550`; `OPAL_USER_SERVICE_API_URL` defaults to
`http://localhost:4555` (with `DEV_OPAL_USER_SERVICE_API_URL` as fallback). Authentication uses the existing
[`BearerTokenStepDef`](src/functionalTest/java/uk/gov/hmcts/opal/steps/BearerTokenStepDef.java) token helper
and the approved scenario test identity. Keep tokens and environment settings in local configuration.

The target requires Release 1C access, `TESTING_SUPPORT_ENDPOINTS_ENABLED=true`,
`REFDATA_CONSUMER_ENABLED=true` and matching publisher/consumer topic, subscription and session routing.
Verify that the agreed `REFDATA_FIXED_DELAY_SECONDS=60` from `.env.shared` reached the running service's
launch configuration. The tests do not change its schedule. Allow for initial startup and fixed delay
after the preceding consumer invocation; acceptance alone does not prove consumption.

```bash
./gradlew test --tests 'uk.gov.hmcts.opal.support.refdata.Prison*Test' --tests 'uk.gov.hmcts.opal.steps.refdata.Prison*Test'
./gradlew integration --tests 'uk.gov.hmcts.opal.service.refdata.prison.PrisonMessageProcessingIntegrationTest'
./gradlew compileFunctionalTestJava checkstyleMain checkstyleFunctionalTest checkstyleTest checkstyleIntegrationTest checkTestJiraAnnotations
./gradlew build
./gradlew functionalOpalTags -Ptags='@PrisonMessageConsumption and not @Ignore'
```

Run the tagged suite serially against a target first verified through publication, observation and
supported cleanup. Its four cases cover a two-record fixture load, same-name amendment, explicit-null
clearing and omitted-field clearing of previously populated optional address lines 2–5. Each update
keeps the name and generated `Long` ID and requires a fresh address-line-1 marker before comparing the
complete GET response. Null optional values may be represented as null or absent; stale non-null
values fail. POST 202 has no response-body assertion.

`PRISON_PROCESSING_TIMEOUT_SECONDS` defaults to 180 and `PRISON_POLL_INTERVAL_SECONDS` to 1; both must
be positive. Each publication shares one deadline across its records and cleanup observation. Polling
stops when the current marker appears; these settings are independent of the consumer schedule.

Setup and amendments use POST `/testing-support/ref-data/topic` with exact `Prison` and `PRIS` values.
GET `/prisons` discovers each owned name's ID; GET `/prisons/{id}` verifies its values. The After hook
resolves pending publications, confirms ownership and DELETEs `/testing-support/ref-data/Prison/{name}`
(URL-encoded name), requiring 204, genuine ID 404 and exact-name list absence. Cleanup runs on assertion
failure too. Accepted or transport-uncertain work that remains unresolved retains its names, UUIDs and
known IDs for investigation; do not republish or delete unresolved work blindly. Cleanup does not
restart an exhausted publication deadline. No functional setup or cleanup uses SQL.

| Scope | Automated evidence and boundary |
| --- | --- |
| AC1 | Controlled two-record fixture load; actual CSDS publication and national dataset completeness need QA evidence. |
| AC3–AC5 (parts) | API-visible persistence, same-name amendment, stable ID and complete address values, including both clearing representations; runtime DB values need QA confirmation. |
| AC6 (processor) | Isolated PostgreSQL integration tests prove exact-message and same-record/new-message idempotency; actual broker duplicate delivery or suppression is outside this evidence. |
| AC8 / AC9 (processor) | Isolated integration tests prove schema-rejected update preservation and rollback of an update plus insert after later handler failure; broker failure outcomes remain outside this evidence. |
| AC2 | Excluded from this automation scope. |

QA handoff: confirm real CSDS/national-load/runtime DB evidence (AC1/AC3/AC5), broker replay or suppression
and agreed stale updates (AC6), repeated initial loads and name changes (AC7), real consumer failures
and transaction outcomes (AC8/AC9), failed-message retention/recovery (AC10), successful retry of the
same failed message (AC11), and disabled/enabled consumption (AC12). These tests do not establish full
Jira completion. PRIS selection and missing-name rejection are outside the four core cases.

Preserve raw `target/zephyr-reports/cucumber-opal-tags.json`,
`build/test-results/functional/opal-tags` and Serenity HTML under `functional-output-demo/report`
before another run overwrites them. If automatic aggregation reused older HTML, run
`./gradlew aggregate --rerun` then `./gradlew copyDemoFunctionalReport` to refresh reports without
republishing data. Helper tests, compilation and dry runs do not establish live functional success;
inspect all four executed cases and every cleanup hook.
