# Opal Fines Service
[![API Docs](https://img.shields.io/badge/API%20Docs-Fines_Services-e140ad.svg)](https://hmcts.github.io/cnp-api-docs/swagger.html?url=https://hmcts.github.io/cnp-api-docs/specs/opal-fines-service.json)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=uk.gov.hmcts%3Aopal-fines-service&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=uk.gov.hmcts%3Aopal-fines-service)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=uk.gov.hmcts%3Aopal-fines-service&metric=coverage)](https://sonarcloud.io/summary/new_code?id=uk.gov.hmcts%3Aopal-fines-service)

## Getting Started

### Prerequisites
- [JDK 21](https://java.com)
- [Docker](https://docker.com)

## Building and deploying the application

### Running the application

#### Environment variables

The following environment variables are required to run the service.

```bash / zsh
AAD_CLIENT_ID= <Ask Team Memebers>
AAD_CLIENT_SECRET=<Ask Team Memebers>
AAD_TENANT_ID=<Ask Team Memebers>
OPAL_TEST_USER_PASSWORD=<Ask Team Memebers>

LAUNCH_DARKLY_SDK_KEY=<Ask Team Memebers>
```

You can also create a shared .env.shred file with these variables you can use the `create_env.sh` script from opal-shared-infrastructure:
But these will only get picked up when running the application with docker.
So for local development, you will need to set these environment variables in your IDE run configuration or terminal session.
```bash / zsh
../opal-shared-infrastructure/bin/create_env.sh
```
#### Caching

Redis has been configured as the default caching provider. When running docker-compose with the local configuration a Redis container will be started.

If starting the opal-fines-service from Intellij or the command line you have the following options:
Follow instructions under 'Running the application locally'

In local env by default opal-fines-service uses simple cache instead of Redis cache. This can be enabled by setting this env variable:
```bash / zsh
OPAL_REDIS_ENABLED=true
```

Alternatively the opal-fines-service can be run using a simple in-memory cache by starting the application with the profile in-memory-caching.

To view the cache - when running against local Redis - Intellij has a free plugin called Redis Helper.
However, if you want to view the cache in staging the plugin doesn't support SSL. Instead, install:

```bash
brew install --cask another-redis-desktop-manager
sudo xattr -rd com.apple.quarantine /Applications/Another\ Redis\ Desktop\ Manager.app
```

You can also run redis container in local docker: (Not required if using Approach 4 as this spins up all your dependencies)
**Bash**:
```bash
  docker-compose up redis
```
**Zsh**:
```zsh
  docker compose up redis
```

**WARNING** - As of 10/02/2026 the recommended docker approach is "Approach 4: Docker with external dependencies"
#### Approach 1: Dev Application (No existing dependencies)

The simplest way to run the application is using the `bootTestRun` Gradle task:

```bash / zsh
  ./gradlew bootTestRun
```

This task has no dependencies and starts up a Postgres database in Docker using [Testcontainers](https://testcontainers.com).
The database is available on `jdbc:postgresql://localhost:5432/opal-fines-db` with username and password `opal-fines`.

To persist the database between application restarts set the environment variable `TESTCONTAINERS_REUSE_ENABLE` to `true`.
Note this does **not** persist data if the Docker container is manually stopped, or through laptop restarts).

#### Approach 2: Dev Application (With existing dependencies)

Use the standard Spring Boot `run` Gradle task:

```bash / zsh
  ./gradlew run
```

This approach can be used if a database is already running and may be preferred if the lack of long-term data persistence
from the previous approach is an issue for development.

#### Approach 3: Docker

Create the image of the application by executing the following command:

```bash / zsh
  ./gradlew assemble
```

Create docker image:

**Bash**:
```bash
  docker-compose build
```
**Zsh**:
```zsh
  docker compose build
```

Run the distribution (created in `build/install/opal-fines-service` directory)
by executing the following command:

**Bash**:
```bash
  docker-compose up
```
**Zsh**:
```zsh
  docker compose up
```

To skip all the setting up and building with Docker, just execute the following command:

```bash / zsh
./bin/run-in-docker.sh
```

For more information:

```bash / zsh
./bin/run-in-docker.sh -h
```
Script includes bare minimum environment variables necessary to start api instance. Whenever any variable is changed or any other script regarding docker image/container build, the suggested way to ensure all is cleaned up properly is by this command:

**Bash**:
```bash
docker-compose rm
```
**Zsh**:
```zsh
docker compose rm
```

It clears stopped containers correctly. Might consider removing clutter of images too, especially the ones fiddled with:

```bash / zsh
docker images

docker image rm <image-id>
```

There is no need to remove postgres and java or similar core images.


#### Approach 4: Docker with external dependencies (e.g. Redis, postgres, azure service bus, user service, logging service, etc) - Recommended approach for development

Ensure you have pulled opal-shared-infrasturcutre as this contains scripts to support docker.

First you will need to ensure you have all repositories downloaded in the same parent direcotry.
To do this automatically you can run the following command from the opal-shared-infrastructure directory:
```bash / zsh
../opal-shared-infrastructure/bin/pull_all_repos.sh
```

Secondly you will need to ensure you have the required environment variables set up in a .env.shared file in the opal-shared-infrastructure/docker-files/ directory. You can use the following command to create this file with the required variables:
```bash / zsh
../opal-shared-infrastructure/bin/create_env.sh
```

Finally to run the application with all external dependencies using docker you can run the following command from the opal-shared-infrastructure directory:
```bash / zsh
../opal-shared-infrastructure/docker-files/scripts/opalBuild.sh -lb
```
Full details of this script and the arguments can be found within the opal-shared-infrastructure repository

* [Link to file on Github](https://github.com/hmcts/opal-shared-infrastructure/blob/master/docker-files/scripts/scripts-readme.md)
* [Link to file locally](../opal-shared-infrastructure/docker-files/scripts/scripts-readme.md)

### Verifying application startup

Regardless of approach followed for starting the application, in order to test if the application is up, you can call its health endpoint:

```bash / zsh
  curl http://localhost:4550/health
```

You should get a response similar to this:

```
  {"status":"UP","diskSpace":{"status":"UP","total":249644974080,"free":137188298752,"threshold":10485760}}
```

### Building the application

The project uses [Gradle](https://gradle.org) as a build tool. It already contains
`./gradlew` wrapper script, so there's no need to install gradle.

To build the project execute the following command:

```bash / zsh
  ./gradlew build
```

### Integration context groups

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

### Functional test tasks

Use the standard functional suite for normal backend functional coverage:

```bash / zsh
  ./gradlew functional
```

This runs the default Opal and Legacy functional suites and publishes the Serenity
functional report under `functional-output/report/`.

Use the tagged Opal functional suite when you need to run only scenarios for a specific
feature-flag or business-area configuration:

```bash / zsh
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalOpalTags
```

You can also pass the tags as a Gradle property instead of an environment variable:

```bash / zsh
  ./gradlew functionalOpalTags -Ptags='@R1BDrop1 and @R1C and not @Ignore'
```

Use the combined tagged wrapper when you want the default Opal suite and the tagged Opal
scenarios in one run, with the same Serenity report and merged JUnit summary flow used by
the standard `functional` task:

```bash / zsh
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalWithTags
```

Use the Zephyr variant when you want the same combined tagged run and the tagged Opal
execution recorded through the existing cucumber-report Zephyr flow:

```bash / zsh
  TAGS='@R1BOff and not @Ignore' ./gradlew functionalWithTagsWithZephyrExecution
```

Common examples:

```bash / zsh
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

### Nightly Jenkins pipeline

`Jenkinsfile_nightly` runs on weekdays using `H 08 * * 1-5`. It uses the HMCTS
nightly pipeline wrapper for `opal/fines-service` and loads the Jira auth token from
the Opal Key Vault for optional Zephyr reporting.

Nightly parameters:

| Parameter | Default | Purpose |
|-----------|---------|---------|
| `Integration` | `true` | Runs the staging integration-test stage. |
| `Functional` | `true` | Runs the staging functional-test stage. |
| `Smoke` | `true` | Runs the staging smoke-test stage. |
| `DemoTaggedFunctionalMode` | `RunR1AOnly` | Selects exactly one demo tagged functional stage: `RunR1AOnly`, `RunR1AAndR1BDrop1Only`, `RunR1AAndR1BDropsOnly`, `RunR1BOffOnly`, or `RunAllFlagsOff`. |
| `ZephyrExecution` | `false` | Creates Zephyr executions; this also runs automatically on Fridays. |

Nightly environments:

| Environment | Fines service | User service | Logging service |
|-------------|---------------|--------------|-----------------|
| `staging` | `https://opal-fines-service.staging.platform.hmcts.net` | `https://opal-user-service.staging.platform.hmcts.net` | `https://opal-logging-service.staging.platform.hmcts.net` |
| `demo` | `https://opal-fines-service.demo.platform.hmcts.net` | `https://opal-user-service.demo.platform.hmcts.net` | `https://opal-logging-service.demo.platform.hmcts.net` |

Nightly stages:

| Stage | Environment | Controlled by | Gradle task flow |
|-------|-------------|---------------|------------------|
| `Integration Tests` | `staging` | `Integration` | `integration`, then `createJiraExecutionFromIntegrationReport` if Zephyr is enabled |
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

- Staging integration publishes the JUnit HTML `Integration Tests Report`.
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
- Staging functional archives to `functional-output`, integration to `integration-output`, and smoke to `smoke-output`.
- Functional and smoke outputs are published from `*/report` with Zephyr payloads under `*/zephyr`. Integration publishes `integration-output/report` and archives `integration-output/zephyr` when the integration Zephyr JSON is generated.
- When `ZephyrExecution=true` or the nightly run is on Friday, the nightly pipeline runs the selected test stage first, publishes its artifacts, then invokes the matching generic Zephyr execution task.

Failure handling:

- A Gradle stage failure marks the nightly build `FAILURE`.
- JUnit-reported test failures for integration, functional, smoke, demo R1A, demo R1A-and-R1B-drop-1, demo R1A-and-R1B-drops, demo R1B-off, and demo all-flags-off are promoted from `UNSTABLE` to `FAILURE`.
- The demo R1A, demo R1A-and-R1B-drop-1, demo R1A-and-R1B-drops, R1B-off, and all-flags-off stages publish to separate artifact directories so later demo-tagged runs cannot overwrite earlier ones.

### CNP Jenkins pipeline

`Jenkinsfile_CNP` uses the standard HMCTS pipeline wrapper for PR and branch builds.
This repo-local Jenkinsfile does not declare its own job parameters.

CNP outputs:

- Integration publishes JUnit XML from `build/test-results/integration`, archives `integration-output/**/*` (including `spring-test-context-cache.json`), and publishes the JUnit HTML `Integration Tests Report` from `integration-output/report`.
- Functional archives `functional-output/**/*` and publishes `Serenity Functional Test Report` from `functional-output/report`.
- Smoke archives `smoke-output/**/*` and publishes `Serenity Smoke Test Report` from `smoke-output/report`.

CNP failure handling:

- JUnit-reported failures for integration, functional, and smoke are promoted from `UNSTABLE` to `FAILURE`.
- Functional and smoke publication rebuild `functional-output/report` and `smoke-output/report` from the raw Serenity output if the packaged report directory is missing.

### Spring Test Context cache report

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

### Zephyr tasks

Zephyr tasks require `JIRA_AUTH_TOKEN` to be exported before the upload task runs:

```bash / zsh
  export JIRA_AUTH_TOKEN=<token>
```

The create and update tasks process an existing test report; they do not run the tests.
Run the matching functional or integration suite first if the report is not already present.
For local tagged runs, make sure the local fines service is already configured with the intended feature-flag state before executing the test command (and LAUNCH_DARKLY_ENABLED=false)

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

optional:
export TEST_URL=https://opal-fines-service.demo.platform.hmcts.net
export OPAL_USER_SERVICE_API_URL=https://opal-user-service.demo.platform.hmcts.net
export OPAL_LOGGING_SERVICE_API_URL=https://opal-logging-service.demo.platform.hmcts.net

To run an individual functional scenario against demo from IntelliJ, open F5 VPN first, run the
scenario once with the feature-file gutter action, then edit the generated temporary run
configuration in `.idea/workspace.xml` or `Run > Edit Configurations...` to add the same demo
environment variables shown above. Re-run the same temporary configuration after saving the
environment variables.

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
| `createJiraTicketsFromFunctionalReport` | Creates and links Jira test tickets from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=functional|smoke|runR1AOnly|runR1AAndR1BDrop1Only|runR1AAndR1BOnly|runR1BOffOnly|runAllFlagsOff`. |
| `updateJiraTicketsFromFunctionalReport` | Updates Jira test tickets from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=functional|smoke|runR1AOnly|runR1AAndR1BDrop1Only|runR1AAndR1BOnly|runR1BOffOnly|runAllFlagsOff`. |
| `createJiraExecutionFromFunctionalReport` | Creates a Zephyr execution from the selected functional-family Zephyr report. Requires `-PzephyrFunctionalStage=functional|smoke|runR1AOnly|runR1AAndR1BDrop1Only|runR1AAndR1BOnly|runR1BOffOnly|runAllFlagsOff`. |
| `createJiraTicketsFromIntegrationReport` | Creates and links Jira test tickets from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `updateJiraTicketsFromIntegrationReport` | Updates Jira test tickets from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `createJiraExecutionFromIntegrationReport` | Creates a Zephyr execution from `integration-output/zephyr/Junit5Report-IntegrationTest.json`. |
| `createJiraTicketsFromR1AIntegrationReport` / `updateJiraTicketsFromR1AIntegrationReport` / `createJiraExecutionFromR1AIntegrationReport` | Runs R1A integration tests and uses `integration-output-r1a/zephyr/Junit5Report-IntegrationR1A.json`. |
| `createJiraTicketsFromR1BIntegrationReport` / `updateJiraTicketsFromR1BIntegrationReport` / `createJiraExecutionFromR1BIntegrationReport` | Runs R1B integration tests and uses `integration-output-r1b/zephyr/Junit5Report-IntegrationR1B.json`. |
| `createJiraTicketsFromR1CIntegrationReport` / `updateJiraTicketsFromR1CIntegrationReport` / `createJiraExecutionFromR1CIntegrationReport` | Runs R1C integration tests and uses `integration-output-r1c/zephyr/Junit5Report-IntegrationR1C.json`. |

## Manual api testing (Postman)

Within the project's postman directory is an importable script to set up api tests in the Postman app.
Current tests cover the following apis:

PUT http://localhost:4550/api/defendant-account
Create a new or update an existing Defendant Account in OPAL

GET http://localhost:4550/api/defendant-account?businessUnitId=${Short}&accountNumber=${String}
Get an existing Defendant Account by business Unit ID and Account Number.

## OpenAPI

The OpenAPI specification is available publicly (see badge at top of README) and when running the application
at `/swagger-ui/index.html`. When running locally this is available at http://localhost:4550/swagger-ui/index.html.


## Style rules
This project we use a common set of styles rules to ensure all changes follow the same structure.
These rules are outlined in the project's style file located at .idea/codeStyles/Project.xml

To ensure we are following the same styles you will need to enable this project style on your IDE to do this following the below instructions.

**Step 1: To to your InteliJ Settings**

![intelij_settings.png](readme_images/intelij_settings.png)

**Step 2: Go to the 'Code Styles' tab**

![intelij_settings_codestyle.png](readme_images/intelij_settings_codestyle.png)

**Step 3: Ensure the global scheme is set to 'Project' under the 'Stored in Project' heading.**

![intelij_settings_codestyle_project.png](readme_images/intelij_settings_codestyle_project.png)

## Azure Service Bus emulator
Some functionality of the application depends on Azure Service Bus. To run and test this functionality locally, you can use an emulator for Azure Service Bus.
This is already bundled with the docker-compose setup.

To view any messages sent to the queues/topics you can use a tool like 'Azure Service Bus Explorer'.
Or you can use the PeekSbEmulator class that is setup in test/java/uk/gov/hmcts/opal/support/PeekSbEmulator.java to do this simply call the main method of this class you can add a argument to specify which queue/topic you want to peek messages from.

## Azurite emulator (for Azure Blob Storage)
This is already bundled with the docker-compose setup.
To view blobs stored in Azurite use 'Azure Service Bus Explorer'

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
