# Database Migrations

## Authority and ownership

Fines owns the Flyway migrations for the Fines PostgreSQL database. Shared
servers and logical databases are provisioned through Opal shared
infrastructure. Local development and integration tests use their own
databases. Treat the checked-in migration tree, application configuration and
Helm values as authoritative for effective locations.

## Migration locations

| Location | Scope |
| --- | --- |
| `ddl` | Schema objects and changes, including tables, constraints, indexes, views, functions and procedures. |
| `data/allEnvs` | Reference and configuration data required wherever the location is selected. |
| `data/{dev,nle,stg,demo,ithc,perfTest}` | Records intended only for the selected environment scope. |

`FLYWAY_LOCATIONS` selects active locations. The application fallback includes
`ddl`, `data/allEnvs`, `data/nle` and `data/dev`. Check
[application.yaml](../src/main/resources/application.yaml) and the
[Fines Helm values](../charts/opal-fines-service/) for the intended target.

## Naming and version allocation

Use `V1_<number>__lower_snake_case_description.sql` for new migrations.
Allocate the version across the whole tree and recheck the intended PR base
before finalising it. Inspect existing names with:

```bash
find src/main/resources/db/migration -type f -name 'V*__*.sql' -print
```

The [Fines workflow](../.github/workflows/flyway-dupe-checker.yml) checks the
migration tree for duplicate versions. It fetches the pull request's target
branch as `origin/pr-base` and passes it to the checker as the comparison ref.
On same-repository PRs it can allocate new versions above that base for
migrations added by the PR and push the update to the PR branch. The
`disable_migration_update` label selects check-only mode and is required for
fork PRs. Run `./bin/ci/flyway-dupe-checker.sh --mode=check-only` locally to
check for duplicates. Review any automated renames and repeat affected
migration checks if the version or order changes.

## Immutability and forward fixes

Applied and base-branch migrations are immutable. Correct problems with a
later forward migration. Preserve historical gaps, naming and checksums.
If a PR-added migration has already run in a persistent environment, resolve
its history before allowing automated renumbering. Coordinate with the owner
of that environment and use check-only mode while resolving it.

## Migration headers

Use a file-level header for schema or data changes and an embedded header
immediately after the dollar-quote opener for each new or replaced routine.
Use both for a mixed migration.

- Identify the OPAL programme, module or file, and describe the specific
  behaviour and scope.
- Record the date, confirmed responsible human contributor, ticket and
  nature of the change. The Flyway filename supplies the migration version.
- In routine headers, document parameters in signature order, including
  mode, purpose, and relevant null or default behaviour.
- For new objects and ordinary schema/data changes, record the current
  change. For replaced routines or views, carry forward trustworthy object
  history and append the current change. Preserve historical attribution
  and raise missing or ambiguous history during review.

For an existing Fines routine and its compatibility history, see
[`p_allocate_till`](../src/main/resources/db/migration/ddl/V1_373__create_p_allocate_till.sql)
and its [SQL cases](../src/dbUnitTest/allocateTillTest/p_allocate_till_unit_tests.sql).
Use current guidance for new work while retaining existing migrations as written.

## Safe schema changes

Assess locks, table rewrites, index creation, constraint validation, statement
duration, and affected row counts. Backfill and verify existing rows before
adding restrictive constraints. Use explicit, descriptive index and constraint
names and keep the migration focused. When application and schema versions
can overlap, record the compatible deployment order and the recovery path.

## SQL readability

Follow nearby maintained formatting. Use consistent indentation and intentional
column names. For inserts, include the target column list and keep the values
readable against that list. Separate substantive clauses and predicates so
reviewers can check filtering, row scope and expected changes.

### Functions and stored procedures

Give each routine a clear database responsibility. Check its signature,
expected row changes, transaction ownership, locks, retries and caller
compatibility. Use table and column types where that preserves the contract.
Keep locks and dynamic SQL as narrow as possible and use parameter binding
for values. Explain any intended side effects or idempotency requirements.

### Exception messages and defaults

Preserve native SQLSTATE and relevant diagnostics unless the public contract
requires deliberate translation. Document and test that translation, including
the response and logs at the caller. Re-raise unexpected failures and protect
atomicity. An unchanged rethrow carries the original diagnostic context.
Apply the maintained Fines error-handling pattern for the affected routine and
verify sensitive context at the boundary where it could be exposed.

### Validation ownership and integrity

Record the requirement source, the layer that enforces it, and the evidence.
Keep database integrity and semantic reference checks enforced by the layer
that owns them. Before removing or moving a check, verify the new owner
enforces the rule at the right point and preserves caller behaviour, failure
diagnostics and atomicity. Treat database integrity, request validation and
safe response/log handling as distinct behaviours to verify.

## Data migrations and environment scope

Use deterministic changes and precise predicates. For a backfill or removal,
record expected row counts and post-migration checks. Review sequence values
after inserting explicit identifiers. Keep production-derived personal data,
credentials, tokens and other secrets out of migrations, fixtures and evidence.

## Connection configuration

Application and container execution use the `OPAL_FINES_DB_*` variables,
`RUN_DB_MIGRATION_ON_STARTUP` and `FLYWAY_LOCATIONS`. With the startup flag
enabled, the application migrates the configured target. With it disabled,
startup fails when a migration is pending.

Direct Gradle Flyway tasks use `FLYWAY_URL`, `FLYWAY_USER`,
`FLYWAY_PASSWORD` and `FLYWAY_LOCATIONS`. The
`migratePostgresDatabase` task can also use `-Pdburl`. Verify the
effective host, port, database, credentials and migration locations before a
command that can modify state. Keep shared environment credentials in
approved secret handling.

## Flyway commands

```bash
./gradlew flywayInfo
./gradlew flywayValidate
./gradlew flywayMigrate
./gradlew migratePostgresDatabase
```

The first two commands inspect migration information and checksums. The last
two write to the configured database. Use a disposable database for development
verification. Administrative operations such as Flyway clean, repair or
baseline, and changes to Flyway history, require explicit authority and an
approved recovery procedure.

## Validation and testing

Follow [Database migration validation](TESTING.md#database-migration-validation)
for Fines' current SQL and integration tests, disposable targets, and how to
record unsupported coverage.

A fresh check starts with empty PostgreSQL and applies the intended locations.
For an upgrade check, record the exact predecessor revision and locations,
apply that migration history, install approved synthetic predecessor state if
the scenario needs it, then apply the candidate changes. Check migration history,
affected objects, preservation of relevant data and business behaviour.
Record cleanup and whether the command failed on assertion errors. A persistent
Compose database and a passing application integration test establish only
the scenario each actually exercised.

## Routine design documentation

When the ticket calls for routine LLD, record the exact signature, defaults,
output and row scope, validation and transaction owners, errors and side
effects, caller compatibility, and case-by-case verification. Link the
implementation and evidence to their revisions. Record an external
publication or approval when it has been independently confirmed.

## Release and recovery evidence

Record deployment sequence, safe recovery or forward-fix steps, expected
health and operational signals, and manual verification. Identify any
unverified location, predecessor or environment assumption. Use the
[Database Definition of Done](DATABASE_DEFINITION_OF_DONE.md) for handoff.
