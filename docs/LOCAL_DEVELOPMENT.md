# Local development

Opal Fines Service runs on Java 21. Use the checked-in Gradle wrapper and Docker
with Compose. Choose a startup path based on the dependencies the change
exercises.

| Path | Use it for |
| --- | --- |
| `./gradlew bootTestRun` | Running the JVM service with development PostgreSQL and Redis containers. |
| `./gradlew run` or IntelliJ | Running against a database and other dependencies you already started. |
| Shared infrastructure Compose | Running the service with the Opal stack, Service Bus and Blob Storage emulators. |
| Standalone Compose | Running the older container setup with its own PostgreSQL and Redis. |

## Run with development containers

From this repository, run:

```bash
./gradlew bootTestRun
```

The development configuration binds PostgreSQL to host port `5432` and Redis
to `6379`. Stop conflicting local containers or processes before starting.
The local database is `opal-fines-db`. Set
`TESTCONTAINERS_REUSE_ENABLE=true` to opt in to Testcontainers reuse for the
development database. Treat this database as disposable.

## Run against existing dependencies

Use `./gradlew run` or a Spring Boot run configuration for the Fines
application in IntelliJ. Set the required `OPAL_FINES_DB_*` variables and
the service URLs for the flows you exercise, using
[application.yaml](../src/main/resources/application.yaml) as the reference.

- Provision approved `AAD_CLIENT_ID`, `AAD_CLIENT_SECRET` and
  `AAD_TENANT_ID` values for interactive authentication. Use the approved
  `OPAL_TEST_USER_PASSWORD` for test-account flows that require it and set
  `OPAL_TEST_USER_EMAIL` when using a different test account.
- Set `LAUNCH_DARKLY_SDK_KEY` when using online LaunchDarkly evaluation. Match
  `LAUNCH_DARKLY_ENABLED` and `LAUNCH_DARKLY_OFFLINE_MODE` to the flow you
  intend to test.
- The application configuration defaults `OPAL_REDIS_ENABLED` to `true`.
  For a host Redis instance, set
  `REDIS_CONNECTION_STRING=redis://localhost:6379`. Set
  `OPAL_REDIS_ENABLED=false` for a local run that uses the in-process cache.
  The standalone Compose service sets this flag to `false`.
- Set credentials through the approved secret store, terminal session or
  private IDE configuration. Keep them out of tracked configuration,
  screenshots, logs, history and test evidence.

## Run with shared infrastructure

Use the shared stack for flows involving User Service, Logging Service, File
Handler, the legacy gateway, Service Bus, or Blob Storage. Keep
`opal-shared-infrastructure` and the participating service repositories under
the same parent directory when using the checked-in Compose includes. Use the
approved HMCTS Azure account and registry access when these commands require
them.

From `opal-shared-infrastructure`, follow its instructions to prepare the
repositories and ignored environment file, then start the local stack:

```bash
./bin/pull_all_repos.sh
./bin/create_env.sh
./docker-files/scripts/opalBuild.sh -lb
```

The shared env file is `docker-files/.env.shared` in the infrastructure
repository. Direct JVM and IntelliJ runs use separately supplied variables.
To debug Fines in the IDE, stop the Fines container, keep the required
dependencies running, and configure the JVM process to use host-accessible
ports. The shared-stack options are described in the
[shared infrastructure script guide](https://github.com/hmcts/opal-shared-infrastructure/blob/master/docker-files/scripts/scripts-readme.md).

The [Fines base Compose file](../docker-compose.base.yml) includes the shared
Service Bus and Blob Storage emulators. Use a local Service Bus explorer or
the [PeekSbEmulator test helper](../src/test/java/uk/gov/hmcts/opal/support/PeekSbEmulator.java)
to inspect local queue messages. Use a Blob Storage client configured for
Azurite to inspect local blobs.

For Legacy role-mapping uploads, provision the `role-mapping` container in
Azurite or set `ROLE_MAPPING_STORAGE_CONTAINER_NAME` to the existing container
used by User Service. Both services must use the same account, container and
filename. `ROLE_MAPPING_FILE_NAME` defaults to `role-mapping.csv`.

## Standalone Compose

The legacy [standalone Compose file](../docker-compose.yml) starts Fines,
PostgreSQL and Redis. Assemble the boot jar before building the image:

```bash
./gradlew assemble
docker compose up --build
```

Check that the container uses the same database username and password as the
standalone PostgreSQL service. The checked-in Compose values for PostgreSQL
and the application's fallback credentials differ. Use a local Compose
override for the application credentials if the startup configuration supplies
no matching values. Use the shared stack for flows requiring the emulators.

For the older helper, see `./bin/run-in-docker.sh -h`. To stop the stack while
retaining local data, use `docker compose down`. Removing volumes deletes the
database and Redis data held there.

## Verify startup and exercise the API

```bash
curl -fsS http://localhost:4550/health
```

Check for `UP` and inspect the relevant dependency health and application logs
for the flow. Use [Swagger UI](http://localhost:4550/swagger-ui/index.html),
the [Bruno collection](../bruno/README.md), or the [Postman collections](../postman/).
For example, the Postman collection includes defendant-account reads by
business unit and account number. Use approved test records and verify the
target environment before any state-changing request.

See [Testing](TESTING.md) for the checks that exercise application behaviour.
