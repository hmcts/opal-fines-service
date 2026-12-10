# Repository Guidelines

This document is the authoritative source for implementation standards in
`opal-fines-service`. When executable configuration disagrees with a
documented fact, executable configuration wins; correct the documentation in
the same change.

## Project structure

- Keep production Java under `src/main/java`. Follow the repository's existing
  package structure and mirror production packages in the applicable test
  source set.
- Keep HTTP controllers under `controllers`, Spring configuration under
  `config`, and Flyway startup behaviour under `config/db/migration`. Place new
  code with the feature or responsibility that owns it rather than creating a
  broad utility package.
- Keep runtime configuration and bundled resources under `src/main/resources`.
- Keep schema migrations in `src/main/resources/db/migration/ddl` and
  environment data in `src/main/resources/db/migration/data/{allEnvs,demo,dev,ithc,nle,perfTest,stg}`.
- Use `src/test/java` for unit tests, `src/integrationTest/java` for
  Spring/database integration tests, and `src/functionalTest/java` for functional
  HTTP tests, the Cucumber functional and smoke runners, and their glue.
  Keep their features under `src/functionalTest/resources/features`.
- Keep database-owned SQL tests under `src/dbUnitTest`. Follow
  [Database migration validation](TESTING.md#database-migration-validation)
  for disposable execution and coverage evidence.
- Keep Helm deployment configuration under `charts/`, quality and security-tool
  configuration under `config/`, supporting assets under `lib/`, and local or
  container helpers under `bin/`.
- Match nearby maintained package, class, method, configuration-property,
  migration, and test naming. Do not introduce an abbreviation without an
  established repository or domain precedent.

## Toolchain and commands

Use Java 21 and the checked-in Gradle wrapper. Treat `build.gradle` and the
wrapper configuration as authoritative for tool and dependency versions.

- Run unit tests: `./gradlew test`
- Run integration tests: `./gradlew integration`
- Run baseline validation: `./gradlew build`
- Run functional tests: `./gradlew functional`
- Run smoke tests: `./gradlew smoke`
- Produce coverage: `./gradlew jacocoTestReport`
- Run configured focused static analysis: `./gradlew checkstyleMain`
- Start the local service with development containers: `./gradlew bootTestRun`

`build` includes unit and integration tests, style and repository checks, and
packaging. Container-backed integration tests require Docker. Functional and
smoke tests require a suitable running service. Follow [Testing](TESTING.md) and
[Local Development](LOCAL_DEVELOPMENT.md) for prerequisites and evidence.

## Formatting and naming

- Follow `.editorconfig` and the configured Checkstyle rules under `config/`.
- Use four-space Java indentation and the configured 120-character line limit.
- Do not use wildcard imports. Keep imports in the configured third-party,
  standard Java, and static groups.
- Keep one top-level Java type per file and use descriptive UpperCamelCase type
  names and lowerCamelCase member, parameter, and local-variable names.
- Keep production and test packages aligned, and name JUnit classes `*Test`.
- Do not suppress compiler, Checkstyle, test, or coverage findings merely
  to make a check pass. Scope an unavoidable suppression to the smallest useful
  target and document why it is safe.

## Java and Spring Boot

- Use the Java and Spring Boot versions installed by the repository; do not
  target unavailable or unreleased framework features.
- Prefer constructor injection for required collaborators and method-parameter
  injection in configuration classes. Avoid field injection in production code.
- Keep the standard application flow from controller to service to repository.
  Controllers own HTTP translation, services own orchestration and transaction
  boundaries, and repositories own persistence.
- Keep controller-facing request and response models separate from persistence,
  legacy, and downstream-client models. Map deliberately when data crosses a
  layer or integration boundary.
- Keep Spring configuration explicit and narrowly scoped. Preserve conditional
  behaviour and environment-variable overrides when changing beans or
  properties.
- Prefer explicit, compile-time-safe types and immutable inputs where practical.
  Do not introduce deprecated API usage as normal implementation practice.
  Handle expected failures precisely; do not catch or convert exceptions
  without preserving useful context and the intended HTTP or startup behaviour.
- Raise existing exceptions in Fines. Put new or changed HTTP exception mappings and diagnostic
  redaction in the shared `OpalGlobalExceptionHandler` in `opal-common-lib`.
  Keep shared handlers generic and select responses by exception semantics.
- Keep public behaviour observable and deterministic. Avoid static mutable state,
  hidden network calls, and work performed as a side effect of object creation.

### API feature flags

Use the agreed release flag on new or changed API controller methods. If a
method lacks a feature flag, ask whether it should be gated and record the
reason for any agreed exception.

## Mapping and coded values

- Prefer MapStruct when the surrounding code uses it. Let MapStruct handle
  direct field mappings, coercions it supports, and collection mapping once
  the element mapping exists. Declare field renames or reusable nested mappers
  explicitly.
- Keep a custom mapping method for deliberate aggregation, domain conversion,
  non-trivial defaults, or a boundary whose exact behaviour needs explicit
  control. Keep mapping focused on transformation and reuse maintained helpers.
  Inspect generated code when ownership, nested mapping, or null handling
  changes. Test observable mapping behaviour, including the relevant
  boundaries and null or empty inputs.
- Keep related mappings from the same source type together when they share a
  responsibility. Delegate nested mapping through `@Mapper(uses = …)` and
  inject Spring-managed mapper interfaces. Use the generated code to verify
  default conversions and test Fines-owned mapping rules, qualifiers, wrappers,
  or null handling through the mapper interface.
- Follow Opal TD.44 for coded display values. Persist the code and map it to a
  display value at the Java response boundary. Check the applicable Tech
  Decision Register entry before introducing a separate database lookup or a
  UI-only mapping. Record applicable decision IDs in the pull request.

## HTTP and OpenAPI

- Follow [OpenAPI Guidelines](OPENAPI_GUIDELINES.md) for source-file ownership,
  shared and resource-specific component naming, cross-file references,
  generated artefacts, and verification.
- Preserve the configured security rules for health, API documentation, and
  technical endpoints. Verify endpoint access against
  [SecurityConfig.java](../src/main/java/uk/gov/hmcts/opal/authentication/config/SecurityConfig.java)
  and retain the existing authentication and authorisation boundaries when
  making changes.
- Use Spring MVC response types and status codes that accurately describe the
  outcome. Validate untrusted request data at the HTTP boundary.
- Keep externally visible contracts explicit and do not expose persistence
  entities as API models.
- Update OpenAPI metadata or contract coverage when an HTTP contract changes.
  Keep `springdoc.packagesToScan` aligned with the packages that own controllers.

## Persistence and transactions

- Use the configured datasource and transaction manager rather than creating
  independent connections or transaction infrastructure.
- Put transaction boundaries around complete service operations and use
  read-only transactions for read flows where appropriate.
- Keep database access out of controllers. Make query, locking, and failure
  behaviour explicit at the persistence boundary.
- Default new JPA associations to lazy loading and fetch the graph required by
  each use case deliberately. Avoid unbounded reads and accidental per-row query
  patterns.
- Preserve PostgreSQL numeric widths through entities, DTOs, API contracts, and
  tests: `smallint` normally maps to `Short`, `integer` to `Integer`, and
  `bigint` to `Long`. Verify a genuine boundary or compatibility requirement
  before adding numeric or string conversion glue.
- For multi-parameter search, pass a typed criteria object through the service
  boundary. Reuse the existing user-state or permissions collaborator for
  business-unit access and compose specifications, projections, or entity graphs
  according to the maintained query patterns.

### Version checks for API writes

- Use `VersionUtils` to parse `If-Match` and compare it with the loaded version
  when an application-level check is needed.
- For API writes that persist directly and require a version bump, check the
  expected version and increment it atomically at the database write, in the
  same transaction as the other changes. With JPA, compare the supplied
  version with the loaded version and use `@Version` to protect the update.
  With SQL, match the expected version and increment it in the same statement.
  For child-only changes, make sure the parent version is checked and bumped
  in that transaction.
- Verify that at most one of two competing writes with the same expected version
  commits. A stale request returns `409 Conflict` and rolls back its changes.

## Flyway migrations

- Treat applied and base-branch migrations as immutable. Use a later forward
  migration to correct an applied change. Follow the
  [Fines PR version-allocation workflow](DATABASE_MIGRATIONS.md#naming-and-version-allocation)
  for migrations added in an open pull request.
- Allocate migration versions across the complete migration tree. Keep schema
  changes in `ddl` and data in the directory for its intended deployment scope.
- Preserve the `RUN_DB_MIGRATION_ON_STARTUP` contract. Startup applies
  migrations when enabled and fails on pending migrations when disabled.
- Assess compatibility, locks, table rewrites, data volume, environment scope,
  and recovery before authoring a migration. Follow [Database Migrations](DATABASE_MIGRATIONS.md)
  for connection safety, routine responsibilities, validation ownership, native
  PostgreSQL diagnostics and release evidence.

## Configuration and operations

- Keep safe local defaults in `application.yaml` and preserve environment or
  mounted-secret overrides for deployed values. Do not hard-code an
  environment-specific hostname, credential, or secret.
- Keep the service port configurable; the local default is `4550`.
- Preserve the configured `/health` and `/prometheus` management endpoints and
  verify operational behaviour when changing Actuator or server configuration.
- Keep Helm values and application configuration aligned. Document new or
  changed environment variables, defaults, secret requirements, and rollout
  implications.
- Use structured, useful logging at appropriate levels. Never log credentials,
  connection strings, access tokens, personal data, or complete sensitive
  payloads.

## Testing

- Add or update tests for changed logic, validation, configuration, error paths,
  and regression-prone boundaries. For changed migration behaviour, use the
  applicable [DB-04 evidence](DATABASE_MIGRATIONS.md#db-04-migration-specific-boundary-contract).
- Use the most focused level that proves the behaviour: unit, integration,
  functional, or smoke. Do not replace focused coverage with a broader test that
  cannot isolate the expected outcome.
- Keep unit tests independent of Docker, PostgreSQL, and external services.
- Use the existing PostgreSQL 17 Testcontainers setup for database-backed
  integration behaviour; do not assume a developer-owned database state.
- For database contract changes, verify the applicable fresh, upgrade, and
  concurrency scenarios. See
  [Database migration validation](TESTING.md#database-migration-validation)
  for the current Fines mechanisms and how to report coverage gaps.
- Functional and smoke tests use `TEST_URL`, defaulting to
  `http://localhost:4550`, and require a suitable running service. Use
  supported UI or application APIs for writes and clean up through supported
  interfaces. Confine SQL fixtures to isolated integration databases and
  disposable database verification.
- Assert observable behaviour rather than implementation details. Use real DTOs,
  value objects, and other simple data carriers in tests; reserve mocks for
  collaborators and external boundaries.
- Record manual scenarios when automated checks do not execute the changed
  behaviour, and state every skipped relevant check with its reason.

## Security and dependencies

- Never add secrets, credentials, tokens, personal data, or production-derived
  records to code, configuration, migrations, logs, comments, fixtures, tests,
  screenshots, or validation evidence.
- Validate untrusted input before using it in SQL, paths, URLs, logs, or other
  sensitive sinks. Prefer parameterised persistence APIs.
- Do not weaken authentication, authorisation, transport, dependency, static
  analysis, or platform security controls without explicit ticket scope and
  review evidence.
- Do not change dependencies or generated dependency state unless the task
  requires it. Reuse the versions and libraries already managed by the build.
- When adding or revising a CVE suppression, include its identifier, rationale,
  narrow scope, explicit expiry date, and mitigating controls.
- Follow [Shared-library upgrades](TESTING.md#shared-library-upgrades)
  for changes to shared Spring configuration, clients, or dependencies.

## Maintainability

- Keep changes focused on the agreed scope. Preserve existing behaviour unless
  the agreed scope requires a change.
- Follow nearby maintained patterns before introducing a new abstraction.
- Avoid unrelated refactoring, speculative generalisation, duplicated logic,
  broad shared state, and unnecessary dependencies.
- Keep classes and methods focused on one clear responsibility. Explain any
  unavoidable increase in complexity, dependency footprint, configuration
  surface, or public API in the pull request.

## Documentation and delivery

- Update the README or supporting documentation when behaviour, configuration,
  commands, integrations, migrations, or workflows change.
- Follow [Contributing](CONTRIBUTING.md) for branches, commits, pull requests,
  approvals, and testing evidence.
- Identify migration, configuration, secret, deployment-order, compatibility,
  and operational implications in the implementation handoff and pull request.
- Report exact verification commands and results. List relevant checks not run
  and explain why; do not claim an external environment or deployment was
  validated unless it actually was.
