# Testing

## Test levels

| Level | Location and command | Evidence |
| --- | --- | --- |
| Unit | `src/test/java`, `./gradlew test` | Isolated behaviour without Docker, a database, or external services. |
| Integration | `src/integrationTest/java`, `./gradlew integration` | Spring context, HTTP contracts, PostgreSQL, persistence and client boundaries. The shared setup uses Testcontainers for PostgreSQL, Redis and Azurite, and can start or reuse the legacy stub. |
| Functional | `src/functionalTest`, `./gradlew functional` or `./gradlew functionalLegacy` | HTTP journeys against a suitable running Fines service with matching dependencies and feature flags. |
| Smoke | `src/functionalTest/resources/features/smoke`, `./gradlew smoke` | The smoke scenarios selected by `SmokeTestRunner` against the intended target. |
| Database | `src/dbUnitTest`, individual SQL scripts | Database-owned routine assertions on a disposable target. See [Database migration validation](#database-migration-validation). |

Functional and smoke suites use `TEST_URL`, defaulting to
`http://localhost:4550`. Supply the relevant service URLs and approved test
identity for the selected scenarios. See [Local Development](LOCAL_DEVELOPMENT.md)
for local startup and dependencies.

## Baseline and focused commands

`./gradlew build` is the baseline for source, build and runtime configuration
changes. `check` includes integration, Jira metadata, integration context
family validation, the context-cache reporter self-test and configured style
checks. `build` also compiles and packages the service. Java changes need the
relevant tests and `./gradlew checkstyleMain`, subject to the explicit user
exception in [AGENTS.md](../AGENTS.md).

```bash
./gradlew test --tests 'fully.qualified.AffectedTest'
./gradlew integration --tests 'fully.qualified.AffectedIntegrationTest'
./gradlew checkstyleMain
./gradlew runAllStyleChecks
./gradlew jacocoTestReport
```

`runAllStyleChecks` runs the configured checks across main, test, integration,
functional and OpenAPI Java source sets. Functional and smoke require a
running service. For documentation-only work, check links, examples and
referenced configuration, and record the checks appropriate to the impact.
See the [Common Definition of Done](COMMON_DEFINITION_OF_DONE.md) for handoff.

The default test lane includes core and extended tests. Use
`./gradlew -PextendedTests=false integration` or set `EXTENDED_TESTS=false`
to run the core lane. Explicit JUnit selections via `--tests` can still
include extended tests. Use `integrationR1A`, `integrationR1B`, or
`integrationR1C` to focus on the corresponding release's controller package.

## Jira story and epic metadata

`./gradlew checkTestJiraAnnotations` validates ownership without calling Jira
or Zephyr. It runs under `check` and `build`.

- Runnable integration test methods declare at least one `@JiraStory` and
  exactly one `@JiraEpic`.
- Runnable Cucumber scenarios and scenario outline examples, including smoke,
  inherit at least one `@JIRA-STORY:<key>` and exactly one `@JIRA-EPIC:<key>`
  through their applicable feature, scenario and examples scopes.
  Scenarios tagged `@Ignore` are excluded.
- Use the real owning story and epic. Unit tests are outside the check.
  Zephyr test-case keys and uploads are separate from ownership validation.

## Test design

Mirror the production packages, use descriptive `*Test` class names and
assert observable outcomes. Use unit tests for branching, validation, mapping,
security and error handling. Prefer focused integration tests for database,
framework and external boundary behaviour. Use real DTOs and value objects.
Reserve mocks for collaborators and external boundaries. Assert actual field
values, state and effects where those are the contract.

For data-changing integration tests, assert the resulting state as well as the
HTTP response. Prefer typed repositories, projections or other compiler-checked
collaborators for assertions. Keep unavoidable static setup and teardown in
focused SQL fixtures, for example with `@Sql`. Use direct SQL in Java tests
when the SQL, migration, view or stored procedure is itself under test.
Resolve the isolated Testcontainers datasource before running setup or cleanup.

For functional, end-to-end and smoke tests, create, change and remove test
data through supported UI or application APIs, including existing Test Support
APIs intended for the environment. This applies to steps, hooks, helpers,
fixtures, setup and teardown. Keep data-changing SQL out of these paths and
report any required coverage that lacks a supported interface. Keep contributions
for test-only requests in test code and test-only support. See the
[review rules](CODE_REVIEW_GUIDELINES.md#mixed-application-and-test-changes)
for changes spanning tests and application code.

The existing [report-template fixture](../src/functionalTest/java/uk/gov/hmcts/opal/steps/report/ReportTemplateDatabaseHooks.java)
uses SQL in setup and teardown for `@ReportTemplateDbFixture`. Before running
these scenarios, verify that the service at `TEST_URL` and the fixture use
the same isolated test database. The fixture resolves its own connection from
`FUNCTIONAL_TEST_DB_*`, with fallbacks to `OPAL_FINES_DB_*` and local defaults.

## Database migration validation

Fines has standalone SQL suites under `src/dbUnitTest`. The Gradle build
currently has no `dbUnitTest` task or pgTAP runner. Keep existing files and
fixture requirements with the database object they cover. For a change to a
database contract, identify the owning cases, update them where needed and
record any unchanged suite demonstrated sufficient for that contract.

### Current Fines SQL verification

- Use an isolated, disposable PostgreSQL database. Resolve its identity and
  active migration locations before applying migrations or executing test
  scripts. Use synthetic fixtures and scope cleanup to test-owned records.
- For a fresh run, apply the intended migrations to an empty database. For an
  upgrade run, establish the exact predecessor with its locations, add the
  synthetic state the scenario needs, then apply the candidate. Verify the
  resulting objects, preserved data and changed behaviour.
- Read the existing SQL before executing it. For example, the
  [allocate-till SQL suite](../src/dbUnitTest/allocateTillTest/p_allocate_till_unit_tests.sql)
  has scripted fixture cleanup and rethrows caught assertion failures. When
  running an existing script with `psql`, enable `ON_ERROR_STOP` and verify
  `plpgsql.check_asserts` for suites that use `ASSERT`. Inspect the outcome
  of each case independently when a legacy script reports failures only in
  its diagnostic output.
- For required concurrency coverage, identify independent sessions, bounded
  coordination, expected results and cleanup. A scenario that cannot run with
  the available tooling remains unverified. Record the enabling work,
  owner or assignment status, and expected evidence. Keep the required check
  open in the [Database Definition of Done](DATABASE_DEFINITION_OF_DONE.md).

See [Database Migrations](DATABASE_MIGRATIONS.md) for connection safety,
release evidence and recovery.

### DB-01 suite semantics

The Fines runner is a tooling prerequisite. Port Maintenance's Gradle-owned
`dbUnitTest` workflow with disposable PostgreSQL, the application's Flyway
version, synthetic fixtures, and independent cleanup. Keep it independent of
Spring, JUnit, and application integration fixtures. Derive supported migration
profiles from Fines configuration and report unexercised locations. Follow
[DB-01](DATABASE_MIGRATIONS.md#db-01-fresh-database-contract) for the database
safety and evidence contract.

### DB-04 pgTAP test placement

Place new migration-specific pgTAP suites directly under `src/dbUnitTest`,
named for the maintained database object. Keep the migration and ticket
association in the test metadata or handoff. Use direct PostgreSQL boundary
assertions. When an existing suite is sufficient, identify it and explain why.
If no direct assertion applies, use the exception wording in the
[DB-04 contract](DATABASE_MIGRATIONS.md#db-04-migration-specific-boundary-contract)
and record the reason.

State whether each assertion applies to the fresh or upgrade path, or both.
Record required upgrade cases the current tooling cannot run as unmet and
identify the enabling work. The [pgTAP suite layout](#pgtap-suite-layout)
and [runner execution contract](#db-10-pgtap-execution) apply to the port.

### Planned DB-06 procedure-side testing

New stored-procedure suites live directly under `src/dbUnitTest`, named for
the maintained procedure and run by the
[DB-01 database-owned suite](#db-01-suite-semantics) once it is available. Keep the
migration and ticket association in the test metadata or handoff. Call the
procedure directly through PostgreSQL rather than through Spring, a backend
repository, or a backend integration-test fixture. Use the DB-03 path for
applicable predecessor state and approved row-dependent scenarios, and align
the checks with the migration's DB-04 assertion declaration.

For each applicable procedure contract, prove the relevant procedure-side
outcomes:

- Successful results and declared database side effects.
- The [common explicit procedure handler](DATABASE_MIGRATIONS.md#exception-messages-and-defaults),
  including deliberate integrity errors and native failures retaining their
  original SQLSTATE and applicable diagnostic fields. Neither may become a
  successful return. An agreed translation has its own explicit expectations.
- The declared affected-row scope.
- Repeat-call and idempotency behaviour where applicable.
- Participation in caller-controlled rollback and atomicity at the declared
  boundary.
- Cancellation and assertion-failure propagation where applicable. The common
  `WHEN OTHERS` handler does not intercept either condition. Distinguish rollback
  of writes in the exception block from ownership of the caller's transaction;
  sequence consumption can still leave gaps.
- When run-status behaviour is relevant, that the procedure does not
  independently create or update run-status records.

The database procedure/backend ownership contract is defined in
[Database Migrations](DATABASE_MIGRATIONS.md#planned-db-06-stored-procedure-responsibility-contract).
Backend transaction and run-status orchestration tests remain outside
`dbUnitTest` and must be tracked separately when required; backend test
ownership is unchanged. Identify the actual backend validation and its tests
before moving a database assertion to another layer.

Unchanged rethrow preserves original messages, details, hints, and context; it
does not sanitise them. Verify caller response and log handling separately with
synthetic markers before claiming protection against diagnostic disclosure.
The common handler emits no additional routine-level log. Any backend context
must use only agreed non-sensitive fields and have its own assertions; native
server logging and pre-entry binding failures are separate concerns.

DB-10 owns reusable assertion mechanics,
command-failing output, and evidence formatting rather than DB-06 duplicating
them here.

## Routine suites and framework gaps

Use the current [Fines SQL workflow](#current-fines-sql-verification) for
supported checks. For pgTAP, follow the [suite layout](#pgtap-suite-layout).
Identify the owning suite, direct assertions, independent sessions for any
required concurrency case, bounded coordination, failure propagation and
verified cleanup. Check coverage from actual execution.

If mandatory coverage requires an unavailable mechanism, include a concrete
enabling task or linked, independently reviewable work package under
[Required prerequisite delivery](CONTRIBUTING.md#required-prerequisite-delivery).
Record the scenario and tooling gap, and make the package's owner or assignment
status, deliverable and current versus proposed interface, consuming-suite
integration, sequence and acceptance evidence explicit. An owner or future
framework reference alone is insufficient. The full delivery plan is blocked
while that package or a required decision is absent; bounded routine work that
does not depend on it can still progress. Keep the required coverage visible
and unmet until the supported SQL/pgTAP mechanism can execute it through the
Fines framework and execution evidence proves it. Do not omit coverage or
claim availability based on a proposed hook. The existing
[DB-03 unmet upgrade requirement policy](#db-04-pgtap-test-placement) still
applies.

## DB-10 pgTAP execution

This section describes the runner contract to adopt from Maintenance. Fines
currently runs individual SQL suites on disposable PostgreSQL. The commands,
profiles, and report paths for the Fines runner must be documented and verified
when that runner is delivered.

- Use a single Gradle-owned runner with disposable PostgreSQL and test-only
  pgTAP. Resolve a matching Flyway version from the application runtime
  dependencies. Record the PostgreSQL and Flyway versions and the migration
  locations used. Fail closed if external database target settings are present.
- Discover new `*_pgtap_tests.sql` suites explicitly. Maintenance also discovers
  legacy suffixes. Preserve Fines' standalone scripts until each migrated
  suite is proven compatible with pgTAP discovery and failure handling.
- Execute each applicable fresh suite in an empty disposable target, with
  native Flyway validation and a no-op repeat check. Use transaction-scoped
  SQL assertions with a positive exact `plan`, `finish()`, and `ROLLBACK`.
  Committed test observations needed across connections must be test-owned
  and explicitly cleaned up. Prove a deliberately failing assertion fails
  Gradle and confirm cleanup even after failure.
- Retain non-sensitive TAP diagnostics, migration and comparison provenance,
  suite results, and cleanup evidence. Report an unexercised profile or
  location as unverified.

### Predecessor upgrade contract

Follow the [DB-03 migration contract](DATABASE_MIGRATIONS.md#db-03-upgrade-path-validation).
Maintenance runs fresh suites and affected registered upgrades per fixed
profile. An explicit full replay covers all registrations eligible for that
profile. Keep each replay target disposable and choose its immediate
predecessor from the profile's numeric Flyway version order.

For automatic replay, validate the complete version inventory, stable
committed migration paths and bytes, and append-only selected history before
creating targets. Use the exact reviewed PR base for comparisons. An uncertain
comparison requires a conservative full replay. History violations remain
failures. Shared runner or lifecycle changes require full replay and the native
framework regression matrix.

Keep the migration's declaration with its owning suite. It identifies the
candidate, affected objects, preservation scope, and compatible assertion
group. Shared dispatch manages preparation, capture, comparison and cleanup.
Record the tested revision and comparison base, selected and excluded
registrations, migration locations, and observed results. Framework acceptance
and each consumer's passing execution are separate evidence.

### Comparison-parent verification

Maintenance also verifies the complete incoming migration batch from the actual
comparison parent on one disposable target per profile. When adopting that
capability, validate the parent's exact profile inventory, apply the batch in
native order, and verify relevant preserved objects and data alongside the new
assertions. Record actual parent, candidate, profiles and skipped locations.
Keep this replay separate from the one-registration predecessor scenario.

### pgTAP file headers

Every new or amended pgTAP suite must start with a file-level header containing
`OPAL Program`, `MODULE`, `DESCRIPTION`, and `CHANGE HISTORY`. Use the filename
for `MODULE` and describe the suite's purpose and scope in `DESCRIPTION`.
Change history must record the date, responsible human contributor, Jira ticket,
and change summary. Never use `Codex` or another agent name as the author; ask
if the responsible contributor is unknown. Preserve trustworthy existing history
and append the current change; do not invent historical entries or add a manual
version number.

For a new suite, the initial entry describes its introduction (for example,
`Initial pgTAP test suite.`) and uses the evidenced creation date. Later entries
describe the test coverage added or changed for the relevant table or routine;
an existing suite receives an update entry, not a new initial-suite entry.

When an existing suite lacks a header, recover its initial entry and relevant
subsequent coverage changes from verified Git or ticket evidence, then append
the current change. Report missing historical details rather than guessing
them. Adding the header must not change executable SQL, fixtures, assertions,
or the pgTAP plan count.

```sql
/**
 * OPAL Program
 *
 * MODULE      : <test_filename.sql>
 *
 * DESCRIPTION : <suite purpose and scope>
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Ticket        Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * DD/MM/YYYY  <contributor> <JIRA-KEY>    <change summary>
 */
```

These conventions apply to new and amended suites; do not modify unrelated
legacy tests solely to add headers.

### pgTAP suite layout

- Give each function or procedure one owning `<routine_name>_pgtap_tests.sql`
  suite. Keep its functional assertions, independent expected results, fixtures
  and real-session coordination together. Catalogue and behaviour checks for a
  database object also share one suite; established schema/reference ownership
  remains intact.
- Place new owning suites directly under `src/dbUnitTest`. Existing suites and
  authoritative data fixtures retain their paths unless relocation is in scope.
  Do not create a directory or phase implementation for every migration.
- Shared support lives under `support/`, loaded only through the fixed framework
  manifest; it owns lifecycle, scoped capture/preservation and cleanup. Optional
  `upgradeCases/` SQL is reserved for declared risk-specific transitions or
  approved synthetic preparation. Fixed regressions live under `framework/`.
  None of these paths is independently discovered as a fresh owning suite.
- Supply a small declaration linking each migration to its owning assertions.
  Keep compatible fresh and historical assertion groups explicit. Reuse shared
  dispatch rather than copying phase guards, observations, commits and cleanup.
  Routine fixtures and concurrency remain SQL-owned; close independent sessions
  and remove only owned records. Custom cases must not include another suite or
  take ownership of shared observation machinery.
- Run assertions and coordination through the Gradle-owned
  `dbUnitTest` pipeline once the Fines runner exists. Do not add Python or shell database test runners,
  including ignored/generated/temporary scripts or executable runbook recipes.
  SQL suites must not use `\!`, `COPY ... PROGRAM` or equivalent shell execution.
  Unrelated metadata/documentation tooling and existing Gradle orchestration
  remain permitted. Report an unavailable required mechanism as a tooling gap.
- README documentation may sit alongside suites. Preserve existing coverage
  when adapting a consumer; framework acceptance alone does not prove it.

```text
src/dbUnitTest/
├── object_pgtap_tests.sql
├── support/manifest.json
├── support/upgrade_contract.sql
├── support/upgrade_dispatch.sql
├── support/parent_transition.sql
├── upgradeCases/                 # optional declared cases only
├── framework/                    # fixed framework regressions
└── README.md
```

### pgTAP scenario introductions

Keep a single object-focused suite and retain its existing assertion
descriptions. Every new or amended suite must introduce each meaningful
behavioural scenario with a SQL comment block explaining `Scenario`, `Setup`,
and `Expected`, enclosed by matching separator lines above and below the block.
Related schema assertions may share a header; do not add manually
maintained test numbering. The required pgTAP `plan` remains unchanged for
comment-only edits.

For example, a missing-parent scenario can be introduced with:

```sql
-- -----------------------------------------------------------------------------
-- Scenario: A Business Unit refers to a parent that does not exist.
-- Setup: Insert a child with parent_business_unit_id = 31999, which is absent.
-- Expected: The foreign key rejects the insert with SQLSTATE 23503.
-- -----------------------------------------------------------------------------
```

Keep headers accurate about fixture dependencies and outcomes, rather than
merely repeating the SQL. This example requires parent `31999` to be absent
and all other insert requirements to be satisfied so that the foreign key is
the reason for rejection. Describe the actual setup when a scenario relies on
earlier fixtures. Choose scenario boundaries from the behaviour being tested,
not a target number of headers or assertions. Adding these introductions must
not change coverage or executable SQL, split the suite, or introduce a new
framework.

## Infrastructure and evidence

Integration tests need Docker for Testcontainers. HTTP functional and smoke
checks need a running service. Record exact commands, results, environments,
and manual scenarios. For every relevant skipped check, record the reason, the
scenario, the setup needed to execute it, and the expected result. A successful
pipeline is not evidence that every changed scenario ran.

For Flyway or SQL changes, follow the fresh-database, upgrade-path, database-boundary, and evidence requirements in [Database Migrations](DATABASE_MIGRATIONS.md).

## Build and CI verification

The [GitHub Actions build](../.github/workflows/ci.yml) runs unit tests.
The CNP and nightly Jenkins hooks below describe verification against their
configured environments. Local `check` and `build` exercise the suites in
their Gradle task graph. Use the actual executed stage and test lane when
recording evidence.

See [Build alerts](BUILD_ALERTS.md) for Teams notifications and delivery checks.

`jacocoTestReport` uses unit and integration data, and Gradle Sonar analysis
depends on that report. [build.gradle](../build.gradle) owns the project key
and exclusions. The Gradle project key ends in `opal-fines-service-v2`;
the README badges use `opal-fines-service`. Verify the active project and the
task output when investigating results or updating the badges.

For a red build, identify the first failing stage and reproduce the smallest
relevant check against the same revision and configuration. Distinguish
compilation, tests, dependency scanning, Sonar quality-gate findings, image
and publish failures, and external infrastructure. Check the failing
dependency path before changing versions. Document any CVE suppression with
its rationale, scope, expiry and mitigating controls. Record exact results
and unresolved environment or compatibility checks in the handoff.

## Shared-library upgrades

For an upgrade such as `opal-common-lib`, record the old and new versions and
trace the consumer's use of changed beans, component and Feign scans, and
conditional configuration. Use a Fines build and context or integration
checks to exercise wiring. For newly optional components, exercise enabled
and disabled configurations, including the disabled case without credentials
or a URL. Exercise an affected remote call when the behaviour crosses a
service boundary.

When releasing a changed shared library, check each direct service consumer
and record its version, verification and any gaps. Distinguish verification
against a local candidate from a consumer build with the published artifact.

## Integration context groups

`integration` remains the authoritative full suite, including for CI. Use a family to isolate a failure or
investigate context-cache/memory behaviour:

| Command | Purpose and example |
| --- | --- |
| `./gradlew -PextendedTests=true integrationBase` | Shared/default contexts and non-Spring integration tests: shared controllers, repositories, and services. |
| `./gradlew -PextendedTests=true integrationOpal` | Explicit Opal-mode contexts: investigate an Opal-specific API or persistence failure. |
| `./gradlew -PextendedTests=true integrationLegacy` | Fixed legacy-mode contexts, including mode properties: investigate gateway/stub integration. |
| `./gradlew -PextendedTests=true integrationSecurity` | Real security/JWT contexts: investigate authentication, permissions, or JWKS failures. Security takes precedence over Opal/legacy mode. |
| `./gradlew -PextendedTests=true integration` | Full integration regression and failures that depend on cross-family ordering or shared state. |

Java 21 and Docker/Testcontainers are required, including the normal integration images and legacy gateway on
port 4553. All five tasks share the existing test JVM, cache limit, lane rules, and local stub setup. Override
`extendedTests=false` for a core-only run; the current `--tests` behaviour still includes explicitly selected
extended tests. Compare runs with the same effective lane and filters.

New or renamed tests are discovered by JUnit. Allocation uses Spring's inherited/merged profiles and inline
properties rather than class-name prefixes. Nested tests remain with their owning class; classes spanning
multiple non-security modes belong to base. The default `integration` profile alone belongs to base.
There is no intentional overlap between the four families. The manual `ReportQueueConnectivityIntegrationTest`
remains excluded, and existing conditional/disabled tests retain their normal gates. Release-specific tasks
are a separate grouping and intentionally overlap these families.

Run `./gradlew checkIntegrationContextFamilies` to generate and verify the complete class inventory without
refreshing Spring contexts. The report lists selection reasons, profiles, and intentional exclusions at
`build/reports/integration-context-families/inventory.json`. It checks class-selector coverage; use
`--test-dry-run` for actual JUnit/lane/filter selection, and real execution for invocation counts and outcomes.
Gradle `--dry-run` only checks the task graph.

Every real family/full run prints test totals, failures, skipped tests, runtime, and a final worker cache/heap
snapshot. Detailed reports are in `build/reports/integration-context-families/<task>/summary.json` and
`worker-<pid>.json`, alongside normal `build/reports/tests/<task>/` HTML and `build/test-results/<task>/` XML.
Full-suite diagnostics are also packaged under `integration-output/diagnostics/` for the existing CI archive.
The worker listener observes Spring's shared cache directly and adds no context configuration. Cache load
failures are distinct from failed tests. Unsupported fields are `N/A`; interrupted worker reports are marked
incomplete. Up-to-date results are labelled and are not fresh measurements. Family Zephyr JSON files use
separate names under `target/zephyr-reports/` and do not overwrite the full-suite report.

For fresh measurements, add `--rerun-tasks --no-build-cache --console=plain` and retain the reports before
rerunning. Cache counters are cumulative within each worker: do not sum snapshots or compare summed family
misses directly with a full-suite cache. Separate family JVMs repeat startup costs and cannot prove the absence
of full-suite failures. Heap limits are not peak RSS. For command-level memory measurements, use
`/usr/bin/time -v` on Linux or `/usr/bin/time -l` on macOS; these do not isolate test-worker memory.
For a Linux worker's peak RSS, capture `VmHWM` from `/proc/<worker-pid>/status` before the worker exits.
The worker PID is recorded in its diagnostic JSON.

## Functional test tasks

Use the standard functional suite for normal backend functional coverage:

```bash
  ./gradlew functional
```

This runs the default Opal functional suite and publishes the Serenity report
under `functional-output/report/`. Run `./gradlew functionalLegacy` separately
for `LegacyTestRunner` against a suitable Legacy target. Its Cucumber JSON is
packaged under `functional-output-legacy/zephyr/`. Use `./gradlew smoke` for
`SmokeTestRunner` and inspect `smoke-output/report/`.

Use the tagged Opal functional suite when you need to run only scenarios for a specific
feature-flag or business-area configuration:

```bash
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalOpalTags
```

You can also pass the tags as a Gradle property instead of an environment variable:

```bash
  ./gradlew functionalOpalTags -Ptags='@R1BDrop1 and @R1C and not @Ignore'
```

Use the combined tagged wrapper when you want the default Opal suite and the tagged Opal
scenarios in one run, with the same Serenity report and merged JUnit summary flow used by
the standard `functional` task:

```bash
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalWithTags
```

Use the named demo tasks and the matching stage selector under
[Zephyr tasks](#zephyr-tasks) when uploading a tagged result.

Common examples:

```bash
  ./gradlew functionalOpalTagsR1AOnly
  ./gradlew functionalOpalTagsR1AAndR1BDrop1Only
  ./gradlew functionalOpalTagsR1AAndR1BOnly
  ./gradlew functionalOpalTagsR1BOffOnly
  ./gradlew functionalOpalTagsAllFlagsOff
  TAGS='(@R1AOff or @R1BOff or @R1CWriteOffOff or @R1CEnforcementOperationalReportingOff or @R1CAdministrationOff or @R1CFinancialMovementsOff) and not @Ignore' ./gradlew functionalOpalTags
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalOpalTags
  TAGS='@R1BDrop1 and @R1C and not @Ignore' ./gradlew functionalWithTags
  TAGS='@JIRA-LABEL:manual-account-creation and not @Ignore' ./gradlew functionalOpalTags
```

## Nightly Jenkins pipeline

`Jenkinsfile_nightly` runs on weekdays using `H 08 * * 1-5`. It uses the HMCTS
nightly pipeline wrapper for `opal/fines-service` and loads the Jira auth token from
the Opal Key Vault for optional Zephyr reporting.

Nightly parameters:

| Parameter | Default | Purpose |
|-----------|---------|---------|
| `Integration` | `true` | Runs the container-backed integration stage. |
| `Functional` | `true` | Runs the staging functional-test stage. |
| `Smoke` | `true` | Runs the staging smoke-test stage. |
| `DemoTaggedFunctionalMode` | `RunR1AAndR1BDropsOnly` | Selects exactly one demo tagged functional stage: `RunR1AOnly`, `RunR1AAndR1BDrop1Only`, `RunR1AAndR1BDropsOnly`, `RunR1BOffOnly`, or `RunAllFlagsOff`. |
| `ZephyrExecution` | `false` | Creates Zephyr executions; this also runs automatically on Fridays. |

Nightly environments:

| Environment | Fines service | User service | Logging service |
|-------------|---------------|--------------|-----------------|
| `staging` | `https://opal-fines-service.staging.platform.hmcts.net` | `https://opal-user-service.staging.platform.hmcts.net` | `https://opal-logging-service.staging.platform.hmcts.net` |
| `demo` | `https://opal-fines-service.demo.platform.hmcts.net` | `https://opal-user-service.demo.platform.hmcts.net` | `https://opal-logging-service.demo.platform.hmcts.net` |

Nightly stages:

| Stage | Environment | Controlled by | Gradle task flow |
|-------|-------------|---------------|------------------|
| `Integration Tests` | Testcontainers | `Integration` | `integration`, then `createJiraExecutionFromIntegrationReport` if Zephyr is enabled |
| `Functional Tests` | `staging` | `Functional` | `clearReports functionalOpal`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=functional` if Zephyr is enabled |
| `Smoke Tests` | `staging` | `Smoke` | `clearReports smokeOpal`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=smoke` if Zephyr is enabled |
| `Demo R1A Functional Tests` | `demo` | `DemoTaggedFunctionalMode=RunR1AOnly` | `clearReports functionalOpalTagsR1AOnly`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=runR1AOnly` if Zephyr is enabled |
| `Demo R1A and R1B Drop 1 Functional Tests` | `demo` | `DemoTaggedFunctionalMode=RunR1AAndR1BDrop1Only` | `clearReports functionalOpalTagsR1AAndR1BDrop1Only`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=runR1AAndR1BDrop1Only` if Zephyr is enabled |
| `Demo R1A and R1B Drop Functional Tests` | `demo` | `DemoTaggedFunctionalMode=RunR1AAndR1BDropsOnly` | `clearReports functionalOpalTagsR1AAndR1BOnly`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=runR1AAndR1BOnly` if Zephyr is enabled |
| `Demo R1B Off Functional Tests` | `demo` | `DemoTaggedFunctionalMode=RunR1BOffOnly` | `clearReports functionalOpalTagsR1BOffOnly`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=runR1BOffOnly` if Zephyr is enabled |
| `All Flags Off Demo Functional Tests` | `demo` | `DemoTaggedFunctionalMode=RunAllFlagsOff` | `clearReports functionalOpalTagsAllFlagsOff`, then `createJiraExecutionFromFunctionalReport -PzephyrFunctionalStage=runAllFlagsOff` if Zephyr is enabled |

The demo tagged stages are intentionally limited to their selected tags. They do not run the
full backend functional suite. `RunR1AAndR1BDrop1Only` runs `@R1A` and `@R1BDrop1`;
`RunR1AAndR1BDropsOnly` runs `@R1A`, `@R1BDrop1`, and `@R1BDrop2`; `RunR1BOffOnly`
runs only `@R1BOff`.

Nightly reports and artifacts:

- Integration publishes the JUnit HTML `Integration Tests Report`.
- Staging functional publishes `Serenity Functional Test Report`.
- Staging smoke publishes `Serenity Smoke Test Report`.
- Demo R1A publishes `Serenity Functional Test Report (Demo R1AOn Only)`.
- Demo R1A and R1B Drop 1 publishes `Serenity Functional Test Report (Demo R1A and R1B Drop 1)`.
- Demo R1A and R1B Drops publishes `Serenity Functional Test Report (Demo R1A and R1B Drops)`.
- Demo R1B Off publishes `Serenity Functional Test Report (Demo R1B Off)`.
- Demo all-flags-off publishes `Serenity Functional Test Report (Demo All Flags Off)`.
- Generic local tagged demo Gradle runs package to `functional-output-demo`; the generic local demo Serenity HTML report is under `functional-output-demo/report`.
- Local `functionalOpalTagsR1AOnly` packages to `functional-output-r1a-only-demo`; the local demo Serenity HTML report is under `functional-output-r1a-only-demo/report`.
- Local `functionalOpalTagsR1AAndR1BDrop1Only` packages to `functional-output-r1a-r1b-drop1-only-demo`; the local demo Serenity HTML report is under `functional-output-r1a-r1b-drop1-only-demo/report`.
- Local `functionalOpalTagsR1AAndR1BOnly` packages to `functional-output-r1a-r1b-only-demo`; the local demo Serenity HTML report is under `functional-output-r1a-r1b-only-demo/report`.
- Local `functionalOpalTagsR1BOffOnly` packages to `functional-output-r1b-off-only-demo`; the local demo Serenity HTML report is under `functional-output-r1b-off-only-demo/report`.
- Local `functionalOpalTagsAllFlagsOff` packages to `functional-output-all-flags-off-demo`; the local demo Serenity HTML report is under `functional-output-all-flags-off-demo/report`.
- Nightly `DemoTaggedFunctionalMode=RunR1AOnly` archives to `functional-output-r1a-only-demo`; the nightly demo Serenity HTML report is under `functional-output-r1a-only-demo/report`.
- Nightly `DemoTaggedFunctionalMode=RunR1AAndR1BDrop1Only` archives to `functional-output-r1a-r1b-drop1-only-demo`; the nightly demo Serenity HTML report is under `functional-output-r1a-r1b-drop1-only-demo/report`.
- Nightly `DemoTaggedFunctionalMode=RunR1AAndR1BDropsOnly` archives to `functional-output-r1a-r1b-only-demo`; the nightly demo Serenity HTML report is under `functional-output-r1a-r1b-only-demo/report`.
- Nightly `DemoTaggedFunctionalMode=RunR1BOffOnly` archives to `functional-output-r1b-off-only-demo`; the nightly demo Serenity HTML report is under `functional-output-r1b-off-only-demo/report`.
- Nightly `DemoTaggedFunctionalMode=RunAllFlagsOff` archives to `functional-output-all-flags-off-demo`; the nightly demo Serenity HTML report is under `functional-output-all-flags-off-demo/report`.
- Functional archives to `functional-output`, integration to `integration-output`, and smoke to `smoke-output`.
- Functional and smoke outputs are published from `*/report` with Zephyr payloads under `*/zephyr`. Integration publishes `integration-output/report` and archives `integration-output/zephyr` when the integration Zephyr JSON is generated.
- When `ZephyrExecution=true` or the nightly run is on Friday, the nightly pipeline runs the selected test stage first, publishes its artifacts, then invokes the matching generic Zephyr execution task.

Failure handling:

- A Gradle stage failure marks the nightly build `FAILURE`.
- JUnit-reported test failures for integration, functional, smoke, demo R1A, demo R1A-and-R1B-drop-1, demo R1A-and-R1B-drops, demo R1B-off, and demo all-flags-off are promoted from `UNSTABLE` to `FAILURE`.
- The demo R1A, demo R1A-and-R1B-drop-1, demo R1A-and-R1B-drops, R1B-off, and all-flags-off stages publish to separate artifact directories so later demo-tagged runs cannot overwrite earlier ones.

## CNP Jenkins pipeline

`Jenkinsfile_CNP` uses the standard HMCTS pipeline wrapper for PR and branch builds.
This repo-local Jenkinsfile does not declare its own job parameters.

CNP outputs:

- Integration publishes JUnit XML from `build/test-results/integration`, archives `integration-output/**/*` (including `spring-test-context-cache.json`), and publishes the JUnit HTML `Integration Tests Report` from `integration-output/report`.
- Functional archives `functional-output/**/*` and publishes `Serenity Functional Test Report` from `functional-output/report`.
- Smoke archives `smoke-output/**/*` and publishes `Serenity Smoke Test Report` from `smoke-output/report`.

CNP failure handling:

- JUnit-reported failures for integration, functional, and smoke are promoted from `UNSTABLE` to `FAILURE`.
- Functional and smoke publication rebuild `functional-output/report` and `smoke-output/report` from the raw Serenity output if the packaged report directory is missing.

## Spring Test Context cache report

The integration tasks enable DEBUG logging for `org.springframework.test.context.cache`. Spring writes a cache snapshot
many times during a suite, in this format:

```text
Spring test ApplicationContext cache statistics: [DefaultContextCache@... size = 4, maxSize = 4, ... hitCount = 920, missCount = 41, failureCount = 0]
```

After `integration`, `integrationR1A`, `integrationR1B`, or `integrationR1C`, Gradle runs the matching context-cache
report task. The parser scans the Gradle HTML test output and selects the valid snapshot with the greatest combined
`hitCount + missCount + failureCount`, so an early snapshot is not reported as the suite result. It reports:

- cache `missCount`, `hitCount`, `failureCount`, `maxSize`, and final observed `size`;
- valid and malformed snapshot counts;
- tests found, executed, failed, and skipped from the JUnit XML;
- summed JUnit suite runtime, Gradle task name, build identifier, and commit identifier.

The human-readable summary appears near the end of the Gradle/Jenkins log. The machine-readable report is archived
with the existing Jenkins integration artifact at `integration-output/spring-test-context-cache.json`. Release-family
runs use the corresponding `integration-output-r1a`, `integration-output-r1b`, or `integration-output-r1c` directory,
and each report identifies its source task.

Run the full suite and generate the report locally with:

```bash
./gradlew integration
```

To regenerate a report from existing Gradle test output without rerunning the suite:

```bash
./gradlew reportIntegrationContextCache
```

Use the JSON fields to compare two downloaded Jenkins artifacts, especially `cache.missCount`, `cache.hitCount`, and
`cache.failureCount`; compare like-for-like task names and test counts. The report is informational only and does not
enforce a regression threshold. Missing or malformed cache output produces a warning and a JSON report with
`status: "missing"`, without failing the build. The reported runtime is the sum of JUnit suite durations rather than
the complete Gradle task wall-clock time, and the selected cache snapshot represents the greatest observed activity
rather than relying on filesystem ordering of HTML report pages.

## Zephyr tasks

Before running an upload task, supply the approved credentials for that task.
The [Gradle Zephyr configuration](../gradle/zephyr.gradle) reads
`JIRA_ACCOUNT_ID`, `JIRA_ACCOUNT_EMAIL`, and `JIRA_AUTH_TOKEN` for Jira, and
`ZEPHYR_ACCESS_KEY`, `ZEPHYR_SECRET_KEY`, and `ZEPHYR_ACCOUNT_ID` for Zephyr.

Generic create, update and execution tasks process an existing report.
Run the matching suite first. Release-specific integration upload tasks run
their named release suite before processing its report. These tasks write to
Jira or Zephyr. Use only an approved account and target.
Before a local tagged run, configure the service for the intended feature
flags. Set `LAUNCH_DARKLY_ENABLED=false` when driving flags from local
configuration.

When reusing reports copied from Jenkins artifacts, place the raw Zephyr JSON in the source location that the
Gradle sync task rebuilds from before the Jira task runs. Do not rely on copying only into the archived
`*-output*/zephyr` folder, because the sync task will recreate that folder from the raw source path.

Local report paths:

| Flow | Gradle task | Raw JSON source path to populate locally | Rebuilt packaged path used by the Zephyr task |
| --- | --- | --- | --- |
| `integration` | `createJiraExecutionFromIntegrationReport` | `target/zephyr-reports/Junit5Report-IntegrationTest.json` | `integration-output/zephyr/Junit5Report-IntegrationTest.json` |
| `integrationR1A` | `createJiraExecutionFromR1AIntegrationReport` | `target/zephyr-reports/Junit5Report-IntegrationR1A.json` | `integration-output-r1a/zephyr/Junit5Report-IntegrationR1A.json` |
| `integrationR1B` | `createJiraExecutionFromR1BIntegrationReport` | `target/zephyr-reports/Junit5Report-IntegrationR1B.json` | `integration-output-r1b/zephyr/Junit5Report-IntegrationR1B.json` |
| `integrationR1C` | `createJiraExecutionFromR1CIntegrationReport` | `target/zephyr-reports/Junit5Report-IntegrationR1C.json` | `integration-output-r1c/zephyr/Junit5Report-IntegrationR1C.json` |
| `functional` | `-PzephyrFunctionalStage=functional createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal.json` | `functional-output/zephyr/cucumber-opal.json` |
| `smoke` | `-PzephyrFunctionalStage=smoke createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-smoke.json` | `smoke-output/zephyr/cucumber-smoke.json` |
| `runR1AOnly` | `./gradlew functionalOpalTagsR1AOnly` then `-PzephyrFunctionalStage=runR1AOnly createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal-tags.json` | `functional-output-r1a-only-demo/zephyr/cucumber-opal-tags.json` |
| `runR1AAndR1BDrop1Only` | `./gradlew functionalOpalTagsR1AAndR1BDrop1Only` then `-PzephyrFunctionalStage=runR1AAndR1BDrop1Only createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal-tags.json` | `functional-output-r1a-r1b-drop1-only-demo/zephyr/cucumber-opal-tags.json` |
| `runR1AAndR1BOnly` | `./gradlew functionalOpalTagsR1AAndR1BOnly` then `-PzephyrFunctionalStage=runR1AAndR1BOnly createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal-tags.json` | `functional-output-r1a-r1b-only-demo/zephyr/cucumber-opal-tags.json` |
| `runR1BOffOnly` | `./gradlew functionalOpalTagsR1BOffOnly` then `-PzephyrFunctionalStage=runR1BOffOnly createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal-tags.json` | `functional-output-r1b-off-only-demo/zephyr/cucumber-opal-tags.json` |
| `runAllFlagsOff` | `./gradlew functionalOpalTagsAllFlagsOff` then `-PzephyrFunctionalStage=runAllFlagsOff createJiraExecutionFromFunctionalReport` | `target/zephyr-reports/cucumber-opal-tags.json` | `functional-output-all-flags-off-demo/zephyr/cucumber-opal-tags.json` |

Examples:

```bash
./gradlew integration
./gradlew integrationR1A
./gradlew integrationR1B
./gradlew integrationR1C
# Or select a release package from the full integration task:
./gradlew integration --tests 'uk.gov.hmcts.opal.controllers.r1a.*'
./gradlew integration --tests 'uk.gov.hmcts.opal.controllers.r1b.*'
./gradlew integration --tests 'uk.gov.hmcts.opal.controllers.r1c.*'
./gradlew createJiraTicketsFromIntegrationReport
./gradlew updateJiraTicketsFromIntegrationReport
./gradlew createJiraExecutionFromIntegrationReport

# Each command runs the named release suite and then sends only that report to Zephyr.
./gradlew createJiraTicketsFromR1AIntegrationReport
./gradlew updateJiraTicketsFromR1AIntegrationReport
./gradlew createJiraExecutionFromR1AIntegrationReport

./gradlew createJiraTicketsFromR1BIntegrationReport
./gradlew updateJiraTicketsFromR1BIntegrationReport
./gradlew createJiraExecutionFromR1BIntegrationReport

./gradlew createJiraTicketsFromR1CIntegrationReport
./gradlew updateJiraTicketsFromR1CIntegrationReport
./gradlew createJiraExecutionFromR1CIntegrationReport

./gradlew functional
./gradlew -PzephyrFunctionalStage=functional createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=functional updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=functional createJiraExecutionFromFunctionalReport

./gradlew smoke
./gradlew -PzephyrFunctionalStage=smoke createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=smoke updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=smoke createJiraExecutionFromFunctionalReport

```

For an approved demo run, connect to the HMCTS VPN and configure the target
URLs in the terminal or IntelliJ run configuration:

```bash
export TEST_URL=https://opal-fines-service.demo.platform.hmcts.net
export OPAL_USER_SERVICE_API_URL=https://opal-user-service.demo.platform.hmcts.net
export OPAL_LOGGING_SERVICE_API_URL=https://opal-logging-service.demo.platform.hmcts.net
```

In IntelliJ, add the variables under **Run > Edit Configurations** before
running the selected scenario from the feature file.

For the named demo Gradle tasks and their Zephyr uploads:

```bash
./gradlew functionalOpalTagsR1AOnly
./gradlew -PzephyrFunctionalStage=runR1AOnly createJiraExecutionFromFunctionalReport

./gradlew functionalOpalTagsR1AAndR1BDrop1Only
./gradlew -PzephyrFunctionalStage=runR1AAndR1BDrop1Only createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1AAndR1BDrop1Only updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1AAndR1BDrop1Only createJiraExecutionFromFunctionalReport

./gradlew functionalOpalTagsR1AAndR1BOnly
./gradlew -PzephyrFunctionalStage=runR1AAndR1BOnly createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1AAndR1BOnly updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1AAndR1BOnly createJiraExecutionFromFunctionalReport

./gradlew functionalOpalTagsR1BOffOnly
./gradlew -PzephyrFunctionalStage=runR1BOffOnly createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1BOffOnly updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runR1BOffOnly createJiraExecutionFromFunctionalReport

./gradlew functionalOpalTagsAllFlagsOff
./gradlew -PzephyrFunctionalStage=runAllFlagsOff createJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runAllFlagsOff updateJiraTicketsFromFunctionalReport
./gradlew -PzephyrFunctionalStage=runAllFlagsOff createJiraExecutionFromFunctionalReport
```

Available Zephyr tasks:

Use the task that matches the populated raw JSON source above.

| Task | Purpose |
| --- | --- |
| `createJiraTicketsFromFunctionalReport` | Creates and links Jira test tickets from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=<stage>` from the table above. |
| `updateJiraTicketsFromFunctionalReport` | Updates Jira test tickets from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=<stage>` from the table above. |
| `createJiraExecutionFromFunctionalReport` | Creates a Zephyr execution from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=<stage>` from the table above. |
| `createJiraTicketsFromIntegrationReport` | Creates and links Jira test tickets from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `updateJiraTicketsFromIntegrationReport` | Updates Jira test tickets from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `createJiraExecutionFromIntegrationReport` | Creates a Zephyr execution from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `createJiraTicketsFromR1AIntegrationReport` / `updateJiraTicketsFromR1AIntegrationReport` / `createJiraExecutionFromR1AIntegrationReport` | Runs R1A integration tests and uses `integration-output-r1a/zephyr/Junit5Report-IntegrationR1A.json`. |
| `createJiraTicketsFromR1BIntegrationReport` / `updateJiraTicketsFromR1BIntegrationReport` / `createJiraExecutionFromR1BIntegrationReport` | Runs R1B integration tests and uses `integration-output-r1b/zephyr/Junit5Report-IntegrationR1B.json`. |
| `createJiraTicketsFromR1CIntegrationReport` / `updateJiraTicketsFromR1CIntegrationReport` / `createJiraExecutionFromR1CIntegrationReport` | Runs R1C integration tests and uses `integration-output-r1c/zephyr/Junit5Report-IntegrationR1C.json`. |
