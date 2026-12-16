# Agent Definition of Done – Database Supplement

## Applicability

Every change must satisfy the
[Common Definition of Done](COMMON_DEFINITION_OF_DONE.md). This supplement also
applies when a change affects database concerns. A change that also affects
backend or application concerns must also satisfy the
[Backend Definition of Done](BACKEND_DEFINITION_OF_DONE.md).

Use [Database Migrations](DATABASE_MIGRATIONS.md) for detailed implementation,
connection-safety, validation, and release guidance. Checked-in executable
configuration and the migration tree remain authoritative when documentation
disagrees with them.

## Migration and data integrity

Detailed requirements are defined in [Migration locations],
[Naming and version allocation], [Immutability and forward fixes],
[Safe schema changes], [Data migration scope], [Connection configuration],
[Flyway commands], and [Release and recovery evidence].

- [ ] Every applicable implementation, connection-safety, command-safety,
  release, and recovery requirement in those sections is satisfied.
- [ ] The final schema, data, and routine behaviour matches the intended domain
  and application contracts, including types, nullability, keys, defaults, and
  routine signatures.
- [ ] SQL identifiers and database object, routine, parameter, and test names
  follow repository conventions; each migration has an accurate description
  and is traceable through the contribution record to its ticket or documented
  non-ticket maintenance context.
- [ ] Constraints and indexes support the intended integrity and access paths
  without unjustified duplication.

[Migration locations]: DATABASE_MIGRATIONS.md#migration-locations
[Naming and version allocation]: DATABASE_MIGRATIONS.md#naming-and-version-allocation
[Immutability and forward fixes]: DATABASE_MIGRATIONS.md#immutability-and-forward-fixes
[Safe schema changes]: DATABASE_MIGRATIONS.md#safe-schema-changes
[Data migration scope]: DATABASE_MIGRATIONS.md#data-migrations-and-environment-scope
[Connection configuration]: DATABASE_MIGRATIONS.md#connection-configuration
[Flyway commands]: DATABASE_MIGRATIONS.md#flyway-commands
[Release and recovery evidence]: DATABASE_MIGRATIONS.md#release-and-recovery-evidence

## Functions and stored procedures

- [ ] Each changed function or procedure has one clear, modular responsibility
  and reuses established common routines where appropriate; helper and
  collection/publication orchestration boundaries follow the
  [DB-06 responsibility contract](DATABASE_MIGRATIONS.md#planned-db-06-stored-procedure-responsibility-contract).
- [ ] Validation rules have a requirement source, enforcement owner, and
  verified coverage under
  [Validation ownership and integrity](DATABASE_MIGRATIONS.md#validation-ownership-and-integrity).
  Simplification preserves native integrity, semantic reference checks,
  supplied-code resolution, and polymorphic target protection where applicable.
- [ ] Routine signatures, effective parameter types and modes, return values,
  SQLSTATE values, and affected application callers remain compatible or have
  an explicit delivery sequence.
- [ ] Reads, writes, locks, and dynamic SQL are restricted to the intended rows
  and safely handle identifiers and untrusted values. Explicit locks have a
  justified caller transaction and concurrent scenario under the DB-06 guidance.
- [ ] Repeat invocation is idempotent or otherwise safe where the business
  contract, retry behaviour, or recovery process requires it.
- [ ] Expected failures produce the routine's documented failure outcome. For
  propagated exceptions, verify native or deliberate exceptions under
  [Native errors and deliberate exceptions](DATABASE_MIGRATIONS.md#native-errors-and-deliberate-exceptions).
  Prechecks and SQLSTATE translations have a documented purpose. Scoped forward
  changes preserve intentional translations, tested caller-visible messages
  and applicable diagnostics. Incompatible changes have explicit agreement,
  caller evidence and regression tests.
- [ ] New Fines procedures use the
  [common explicit exception handler](DATABASE_MIGRATIONS.md#exception-messages-and-defaults)
  where it fits the transaction boundary and error contract. A changed
  diagnostic exposure or moved request-validation rule identifies the actual
  backend owner and its response/log or validation evidence. Record any
  separately owned unmet dependency.
- [ ] Verify transaction boundaries and run-status ownership against the
  [DB-06 contract](DATABASE_MIGRATIONS.md#planned-db-06-stored-procedure-responsibility-contract).
  Scoped forward changes preserve the existing ownership, including documented
  database-owned orchestration. A change to ownership or established failure
  handling has explicit agreement and targeted tests for applicable transaction
  outcomes, persisted job status and error evidence.

## Validation and SQL testing

Detailed evidence requirements are defined in
[Database validation and testing](DATABASE_MIGRATIONS.md#validation-and-testing)
and [Testing](TESTING.md#infrastructure-and-evidence).

- [ ] Every applicable database validation and testing requirement in those
  sections passes against the final change.
- [ ] Migration and SQL validation uses a disposable PostgreSQL environment,
  never a shared environment, and the disposable environment is destroyed
  afterwards.
- [ ] Every migration or SQL change that creates or changes an observable
  database contract has [DB-04 evidence](DATABASE_MIGRATIONS.md#db-04-migration-specific-boundary-contract)
  or a reviewed no-assertion exception with the reason recorded. Use a new or
  updated database-owned SQL suite, an unchanged suite shown to cover the
  contract, or a scoped, repeatable direct PostgreSQL check for a small
  migration.
- [ ] SQL checks cover applicable success, empty, validation, failure, boundary,
  repeat, concurrency, and row-scope outcomes.
- [ ] Record the SQL or commands and results for applicable fresh and upgrade checks,
  including any required locations that were unverified. Check individual
  outcomes when a script can report failures without a failing exit status.
- [ ] Test setup and cleanup are deterministic, order-independent, and limited
  to the test-owned records.
- [ ] Follow [Database migration validation](TESTING.md#database-migration-validation)
  for the current Fines entry points. Record required scenarios that the
  available tooling cannot execute, the enabling work and the responsible role
  or assignment status. A required, unverified scenario remains an unmet
  criterion.

## Release readiness

- [ ] Applicable monitoring, health, and operational verification are defined,
  including the signals and expected results.

## Documentation

- [ ] Applicable database LLDs, data models, object definitions, flow or
  interaction documentation, object comments, reference output, and ownership,
  dependency, compatibility, and recovery information reflect the final
  change.
- [ ] Required function/procedure LLDs meet
  [Routine LLD documentation](DATABASE_MIGRATIONS.md#routine-lld-documentation),
  including effective types, modes, record effects, intended versus verified
  callers, errors, performance evidence, ownership, and per-routine diagram
  applicability. Used diagrams have both render/visual and implementation-logic
  checks recorded.
- [ ] Where the exact LLD Acceptance Criterion requires publication, authorized
  scoped updates preserve fresh page content, and saved URLs/versions where
  exposed, persisted-content readback, affected-object coverage, and applicable
  diagram/media checks demonstrate that criterion. A local draft or unverified
  save is not reported as completed publication.

## Review readiness

- [ ] The review covers every changed migration and database-owned SQL suite,
  including Flyway ordering, environment scope, data integrity, transaction
  ownership, locking, performance, and failure behaviour.
- [ ] Required human SQL peer review and QA review are identified as pending
  unless direct evidence confirms they are complete.

## Database handoff

- [ ] Changed database objects and scripts, migration versions and locations,
  target environments, dependencies, and deployment sequence are provided.
- [ ] Exact validation commands, PostgreSQL version and target, selected
  locations, timings, results, and reasons for skipped checks are provided.
- [ ] Expected affected rows, post-migration queries, locking, duration,
  compatibility, downtime, monitoring, and recovery implications are provided
  where applicable.
