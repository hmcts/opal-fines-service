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
`LJA_OBSERVATION_SECONDS` to 10 (rejection observation); all must be positive. Rejection observation
runs for at least its configured period, with any final in-flight GET bounded by the normal finite GET
timeout. Each create or update may wait for a separate consumer cycle. PR deployments set
`REFDATA_FIXED_DELAY_SECONDS` to 15 for their own subscriptions. The application defaults to 300 seconds.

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

### POST /tills owner identifier

POST /tills persists the authenticated user's non-blank FINES `businessUnitUserId`
for the requested business unit in `tills.owned_by`. Missing membership or a
null/blank identifier returns 403 before writes. Owner name, report requester
metadata and existing till data are unchanged. No migration is required.

## Prisons publication regression (PO-11091)

The five `@PrisonMessageConsumption` cases cover combined two-record publication/republication,
same-name address amendment, explicit-null clearing, omitted-field clearing, and immediate publisher
schema rejection of an invalid batch. Existing prison processor integration coverage is unchanged.
These controlled functional publications do not establish national-load reconciliation, broker
redelivery, consumer rollback or message-recovery rules.

The four publication cases carry `@ExtendedTest` (the address-clearing outline contributes two
cases). The immediate invalid-batch check remains in core. Existing nightly/default extended
execution and explicit opt-in retain the full feature; regular core builds select only invalid-batch
validation. Publications still request an immediate consumer pull through the existing endpoint.
No Gradle runner, tag-selection or pipeline change is needed.

Each publication case uses unique scenario names and a fresh address marker, verifies all exposed
address values and preserves original IDs with one exact-name match. Cleanup resolves the active
publication before deleting only positively identified scenario-owned records through the test-support
API, then verifies absence by both ID and exact name. Unresolved publications retain their records
and report message IDs/names. Setup and cleanup use no SQL; older/other-run records are not deleted.

Use an authenticated Fines target with Release 1C, `TESTING_SUPPORT_ENDPOINTS_ENABLED=true` and
`REFDATA_CONSUMER_ENABLED=true`, with matching publisher/consumer routing for extended cases.
`TEST_URL` defaults to `http://localhost:4550`; authentication uses the existing user-service settings.
`PRISON_PROCESSING_TIMEOUT_SECONDS` defaults to 60 and `PRISON_POLL_INTERVAL_SECONDS` to 1; both
must be positive. Publications use `POST /testing-support/ref-data/topic?triggerPull=true`, matching
Prosecutor tests: the existing endpoint sends the message and requests an immediate consumer pull
when the consumer is available. This avoids relying solely on the next scheduled pull; it does not
bypass Service Bus or guarantee immediate persistence. GET polling still verifies the publication
marker and expected fields. One deadline covers each publication, including cleanup observation,
without restarting an exhausted deadline. A confirmed schema rejection ends publication tracking
before absence assertions so failed assertions do not wait for a rejected message to be consumed.

Logs include the target URL, scenario/run/message IDs, generated names, response status, elapsed
processing time, observed IDs, and cleanup verification; credentials and full payloads are excluded.

```bash
# Helper tests and checks
./gradlew test --tests 'uk.gov.hmcts.opal.support.refdata.Prison*Test' --tests 'uk.gov.hmcts.opal.steps.refdata.Prison*Test'
./gradlew compileFunctionalTestJava checkstyleMain checkstyleFunctionalTest checkstyleTest checkTestJiraAnnotations

# Core lane: only the quick invalid-batch case
./gradlew functionalOpalTags -PextendedTests=false -Ptags='@PrisonMessageConsumption and not @Ignore'

# Extended cases only: four publication cases
./gradlew functionalOpalTags -PextendedTests=true -Ptags='@PrisonMessageConsumption and @ExtendedTest and not @Ignore'

# Full Prisons feature: all five cases
./gradlew functionalOpalTags -PextendedTests=true -Ptags='@PrisonMessageConsumption and not @Ignore'
```

These commands require the configured running services unless `CUCUMBER_EXECUTION_DRY_RUN=true`.
Compilation/helper checks and dry runs do not establish live acceptance. Preserve
`target/zephyr-reports/cucumber-opal-tags.json` and inspect each case and its cleanup evidence in
`functional-output-demo/report`. Deployed Service Bus smoke coverage is a separate concern.

## Prosecutor publication regression

The `@ProsecutorMessageConsumption` scenario publishes
`src/functionalTest/resources/refdata/prosecutor/publication.json` to the test-support topic, polls
`GET /prosecutors/{prosecutor_code}` for the expected prosecutor fields, then deletes the scenario-owned
record through `/testing-support/ref-data/Prosecutor/{prosecutor_code}` and confirms it is absent. The
fixture uses prosecutor code `318`; the scenario first confirms that code is absent and will not delete
an existing record. Reference Data Message Consumption, the test-support endpoint, and release/auth
configuration must be enabled on the selected service.

The consumer processes messages asynchronously. `PROSECUTOR_PROCESSING_TIMEOUT_SECONDS` defaults to 660
and `PROSECUTOR_POLL_INTERVAL_SECONDS` defaults to 1; both must be positive. Run the scenario serially
against a disposable environment so another publisher cannot claim code `318` between the absence
check and publication.
