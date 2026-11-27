# Code Review Guidelines

## Review objective

Review the changed code and affected behaviour. Report concrete correctness,
security, data, operational, or delivery risks introduced or worsened by the
change. Run deterministic formatting checks and keep implementation preferences
as advisory feedback.

## Severity

- **P0 critical** — widespread or irreversible harm, sensitive-data exposure,
  or critical compromise.
- **P1 high** — supported behaviour, security, data integrity, migration safety,
  or deployment is materially broken.
- **P2 medium** — a reproducible material defect with limited impact.

Give optional improvements as advisory feedback when requested.

## Resolve the review scope

1. Resolve the repository, target revision, intended base, and merge base.
   Use staged and unstaged changes for a worktree review. Use the first parent
   for an explicit commit review unless a branch-level comparison was requested.
   When reviewing a branch, compare from the merge base with the intended PR base.
2. State the review revision and any fallback used when the base is unclear.
   Inspect a remote revision in isolation and preserve unrelated checkout changes.
3. Inspect affected callers, test fixtures, runtime configuration, migrations,
   external clients, and bundled or generated contracts as well as changed files.
4. Use the relevant commands in [Testing](TESTING.md). Record exact results and
   any omitted check, its required setup and the expected result. Review CI
   failures using the failing stage and its logs as described under
   [Build and CI verification](TESTING.md#build-and-ci-verification).

## Design and implementation-plan review

Use [Design and planning evidence](CONTRIBUTING.md#design-and-planning-evidence)
and [Required prerequisite delivery](CONTRIBUTING.md#required-prerequisite-delivery)
to check every Acceptance Criterion and mandatory repository requirement has
a concrete route to completion.

- Verify that each check uses a supported mechanism or a concrete enabling work
  package, with an owner, delivery order, consumer work, and acceptance evidence.
- Keep separately owned work within its agreed scope. Record missing prerequisites,
  what can progress independently, and the remaining consumer verification.
- Report an unspecified mandatory completion route as a delivery finding for
  a plan claiming to cover the whole delivery.

## Backend review checks

- Check request and response semantics, validation, exception mapping,
  authentication, and authorisation in all affected Opal and Legacy modes.
- Look for persistence, Legacy, or downstream DTOs leaking into HTTP contracts.
  Reuse maintained validators, mappers, and exception handlers and avoid
  repeating validation already enforced at the applicable boundary.
- Trace database-backed types through OpenAPI, generated Java, DTOs, mappers,
  services, repositories, entities, and tests. Preserve numeric widths,
  API casing, and documented compatibility exceptions. Review bundled and
  generated names when OpenAPI components move or change.
- Check transaction boundaries, fetch behaviour, query count, locking, and
  data integrity. Test persistence with typed collaborators or focused native
  database coverage according to [Testing](TESTING.md#test-design).
- Check configuration defaults, operational endpoints, sensitive logging,
  dependency suppressions, and supported startup and deployment paths.
- Confirm tests prove the affected behaviour. Prefer actual DTOs and observable
  results. In functional and smoke scenarios review writes in steps, hooks,
  fixtures, helpers, and cleanup, including any paths executed by CI.
  Use [supported test interfaces](TESTING.md#test-design).

## Database review checks

- Check Flyway order, version allocation, applied and base-branch history,
  environment scope, deployment compatibility, and migration headers under
  [Database Migrations](DATABASE_MIGRATIONS.md).
- Verify that validation and integrity rules have an evidenced owner. Check
  transaction ownership, locks, retries, parameter and result compatibility,
  affected rows, SQLSTATE and required diagnostics, and safe API and log output.
  Unchanged rethrow preserves the original error, including sensitive context
  if it was already present.
- Identify the SQL suite or integration checks that own each observable change.
  Check fixture isolation, fresh and predecessor scenarios, and independent
  sessions for required concurrency coverage. Check whether assertion failure
  fails the command used and whether cleanup is verified.
- Record any missing verification mechanism and the owner or assignment status
  of its enabling work. See [Database migration validation](TESTING.md#database-migration-validation).

## Mixed application and test changes

When a diff contains both application and test changes, ask reviewers to
confirm that QA contributions are limited to tests and test-only support and
that developers own application changes, including agent-assisted changes.
Record this as a manual verification item. Determine ownership from evidence
and leave contributor roles unconfirmed when evidence is unavailable.

## Review output

Order findings by severity. Each finding includes its severity, concise title,
smallest useful line range, triggering scenario, impact, and practical correction.
State when there are no qualifying findings, and identify remaining assumptions
and verification gaps. Apply the relevant Definitions of Done at handoff.
