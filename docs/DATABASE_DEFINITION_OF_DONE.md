# Agent Definition of Done – Database Supplement

## Applicability

Every change must satisfy the
[Common Definition of Done](COMMON_DEFINITION_OF_DONE.md). This supplement also
applies when a change affects database concerns. A change that also affects
backend or application concerns must satisfy the
[Backend Definition of Done](BACKEND_DEFINITION_OF_DONE.md).

Use [Database Migrations](DATABASE_MIGRATIONS.md) for implementation,
connection safety, validation and release guidance. Checked-in executable
configuration and the migration tree remain authoritative.

## Migration and data integrity

- [ ] Naming, version allocation, immutability, and environment scope are
  correct. The migration is traceable to its ticket or documented maintenance
  context.
- [ ] The final schema, data and routine behaviour match the intended domain
  and application contracts, including types, nullability, keys, defaults and
  routine signatures.
- [ ] Locks, indexes, constraints, data volume, compatibility, and deployment
  order have been assessed. Any expected backfill or destructive row changes
  have bounded scope and verified counts.

## Functions and stored procedures

- [ ] Each changed routine has a clear database responsibility and reuses
  established routines where appropriate.
- [ ] Each validation rule has an evidenced owner. Integrity, native PostgreSQL
  failure behaviour and required diagnostics are preserved or have an agreed,
  verified contract change.
- [ ] Parameters, results, affected rows, transaction ownership, locks, retry
  and repeat behaviour have been verified where applicable.
- [ ] The application handles propagated errors as intended. Logs and
  responses protect sensitive details.

## Validation and SQL testing

- [ ] Each observable database change maps to a new or updated SQL suite, a
  demonstrated sufficient existing suite, or a documented reason no
  database-owned behavioural assertion applies. Record any complementary
  integration coverage.
- [ ] Validation uses disposable PostgreSQL. Record the migration locations,
  exact migration and predecessor revisions where relevant, synthetic fixture
  scope, verification commands, assertion results and cleanup.
- [ ] Checks cover the applicable fresh, upgrade, failure, repeat, row-scope,
  and concurrency scenarios. Confirm failed assertions fail the command used,
  or inspect and report assertion output explicitly for a legacy script.
- [ ] Follow [Database migration validation](TESTING.md#database-migration-validation)
  for the current Fines entry points. Record required scenarios that the
  available tooling cannot execute, the enabling work and the responsible role
  or assignment status. A required, unverified scenario remains an unmet
  criterion.

## Release readiness

- [ ] Record compatibility, release order, health and monitoring signals,
  recovery or forward-fix steps, and required human checks.

## Documentation and review readiness

- [ ] Migration headers and any required routine design documentation reflect
  the implementation and identify the responsible human contributor.
- [ ] Review covers migration safety, SQL test scope, database and caller
  responsibilities, and verification evidence. Resolve blocking findings and
  repeat affected checks.

## Database handoff

- [ ] Provide the migration revisions and locations, the affected database
  contracts, evidence for applicable checks, and any outstanding requirement.
