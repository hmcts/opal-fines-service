# Code Review Guidelines

## Review objective

Review the changed code and affected behaviour. Report only concrete
correctness, security, data, operational, or delivery risks introduced or
worsened by the change. Ignore deterministic formatting and unsupported
implementation preferences.

## Severity

- **P0 critical:** widespread or irreversible harm, sensitive-data exposure,
  or critical compromise.
- **P1 high:** supported behaviour, security, data integrity, migration safety,
  or deployment is materially broken.
- **P2 medium:** a reproducible material defect with limited impact.

Optional improvements are not findings unless advisory feedback was requested.

## Resolve the review scope

1. Resolve the repository, target revision, intended base, and merge base.
   Use staged and unstaged changes for a worktree review. Use the first parent
   for an explicit commit review unless a branch-level comparison was requested.
   When reviewing a branch, compare from the merge base with the intended PR base.
2. State the review revision and any fallback used when the base is unclear.
   Inspect a remote revision in isolation and preserve unrelated checkout changes.
   For a follow-up, compare each open review point with the revised diff and
   verify the relevant scenarios actually ran at the reviewed revision.
3. Inspect affected callers, test fixtures, runtime configuration, migrations,
   external clients, and bundled or generated contracts as well as changed files.
4. Use the relevant commands in [Testing](TESTING.md). Record exact results and
   any omitted check, its required setup and the expected result. Review CI
   failures using the failing stage and its logs as described under
   [Build and CI verification](TESTING.md#build-and-ci-verification).

## Design and implementation-plan review

Use [Design and planning evidence](CONTRIBUTING.md#design-and-planning-evidence)
and [Required prerequisite delivery](CONTRIBUTING.md#required-prerequisite-delivery)
to check every applicable Acceptance Criterion, agreed outcome and mandatory
repository requirement has a concrete route to completion, separately from
assessing the proposed code.

- Verification uses a currently supported mechanism, or an enabling task or
  linked work package defines the missing capability, ownership, sequencing,
  consumer integration and acceptance evidence.
- Separately owned work retains its agreed scope. Missing prerequisites are
  explicitly identified; independent work and blocked delivery steps are
  distinguished without claiming unsupported execution or completion.
- Review records the remaining prerequisite delivery and consumer evidence.
  A sound routine design or absence of SQL findings does not establish that
  the full delivery plan is executable or that the ticket is complete.

Report an unspecified mandatory completion route as a delivery finding when
reviewing a plan intended to cover the whole delivery. A future check with a
concrete task, dependency and required evidence is not a defect merely because
the implementation has not yet run it.

## Backend review checks

- Request and response correctness, validation, exception mapping, and HTTP
  semantics across applicable Opal and Legacy modes. Verify [Fines OpenAPI](OPENAPI_GUIDELINES.md)
  sources, bundled names, generated types, and numeric widths.
- Check new or changed API controller methods against the
  [API feature flag rule](REPO_GUIDELINES.md#api-feature-flags). Query missing
  flags and verify the recorded reason for any agreed exception.
- Transaction boundaries, persistence fetch behaviour, query count, locking,
  and data integrity.
- Check that API writes use `VersionUtils` for `If-Match`. Where direct
  persistence requires a version bump, verify the database checks and bumps the
  version atomically in the same transaction. Review evidence that a stale
  request returns `409 Conflict` and rolls back when writes compete. Follow
  [Version checks for API writes](REPO_GUIDELINES.md#version-checks-for-api-writes).
- Flyway ordering, immutability, environment scope, deployment compatibility,
  and the safety checks in [Database Migrations](DATABASE_MIGRATIONS.md).
  Check [migration header authors](DATABASE_MIGRATIONS.md#required-header-fields)
  identify the confirmed responsible human contributor rather than an agent.
- Secret handling, log safety, configuration defaults, operational endpoints,
  and dependency suppressions.
- For procedure changes, verify SQLSTATE, caller-visible messages and applicable
  diagnostics against the
  [error contract](DATABASE_MIGRATIONS.md#native-errors-and-deliberate-exceptions).
  Check the
  [declared validation owner](DATABASE_MIGRATIONS.md#validation-ownership-and-integrity).
  An unchanged rethrow does not sanitise native errors; changed exposure requires
  separate caller response/log evidence. Keep database and backend coverage
  distinct and report a missing owner or test dependency accurately.
- Test coverage for likely regressions and evidence for required checks.
  For new tests, check what outcome they add and whether an existing case or
  cheaper test level could prove it. Check the reason for a new Spring context,
  container or substantial wait. See [Choosing test coverage](TESTING.md#choosing-test-coverage).
  Check that core retains the important regression checks and that affected
  Extended cases were verified. See [Choosing core or Extended](TESTING.md#choosing-core-or-extended).
  Check what a failure would tell the maintainer, including failures in cleanup.
  Apply [Deterministic test outcomes](TESTING.md#deterministic-test-outcomes)
  to every test lane. Check functional and smoke writes through supported
  interfaces as described in [Testing](TESTING.md#test-design).
- Check [SQL layout](DATABASE_MIGRATIONS.md#sql-readability) and verify that
  changed SQL tests describe their fixture dependencies and expected outcomes
  accurately.
  Formatting alone remains outside defect findings under the review objective.

## Database review checks

For database designs and implementation plans, apply the
[general plan-review checks](#design-and-implementation-plan-review) and verify
the applicable migration, SQL-testing and upgrade requirements. Work affecting
both backend and database concerns must satisfy both sets of relevant review
checks.

Use the [routine responsibility contract](DATABASE_MIGRATIONS.md#planned-db-06-stored-procedure-responsibility-contract),
[routine LLD guidance](DATABASE_MIGRATIONS.md#routine-lld-documentation), and
[Testing](TESTING.md#routine-suites-and-tooling-gaps) to check the following
against the changed contract and its delivery evidence:

- The routine implements its agreed database responsibility, with any
  backend/API or UI work separately identified and owned. Detailed request
  validation has an evidenced owner; moving a rule out of SQL requires verified
  coverage before the relevant database call. A rule in design collateral or a
  precedent from another service alone does not prove its execution layer.
- Database integrity and mapping rules remain enforced, including relationships
  that an existing constraint cannot express. Any explicit check that duplicates
  a constraint or native PostgreSQL failure has a concrete contract reason;
  simplification preserves the required SQLSTATE, diagnostic context, atomicity,
  and caller behaviour. Verify the documented failure outcome, including
  persisted failure status and error evidence for database-owned jobs where
  applicable.
- New Fines procedures use the
  [common outer exception block](DATABASE_MIGRATIONS.md#exception-messages-and-defaults)
  where it fits the transaction boundary and error contract. Scoped forward
  changes preserve intentional error translations, tested caller-visible
  messages and applicable diagnostics. An incompatible change needs explicit
  agreement, caller evidence and regression tests, including applicable
  response and log checks. A SQLSTATE appearing only in error text is not
  preserved code. Preserve immutable migrations and do not treat INSERT
  formatting as a runtime defect.
- Parameters, outputs, affected rows, transaction ownership, run-status
  ownership, locks, retry behaviour, and compatibility match the agreed routine
  scope. Check both backend-owned boundaries and existing documented
  database-owned orchestration. Require explicit agreement and targeted tests
  for changes to ownership or established failure handling. Additional guards,
  locks, or cross-layer changes need evidence of the supported scenario and owner.
- Each changed database contract has applicable
  [DB-04 evidence](DATABASE_MIGRATIONS.md#db-04-migration-specific-boundary-contract)
  with independent expected results, or a justified no-assertion decision.
  Identify the affected objects and the data and behaviour that must survive
  an upgrade.
- Evidence identifies the migration locations and revisions used for each
  applicable [fresh or upgrade check](TESTING.md#current-fines-sql-verification).
  For required concurrency coverage, verify that the scenario uses independent
  sessions and bounded coordination. Record required scenarios that remain
  unverified, the reason, and the enabling work and its owner.
- Required database LLD, object, interaction, and ownership evidence reflects
  the delivered implementation and points to the actual reviewed source and revision.
  Report completed external publication or approval only with direct evidence.

Apply the impact-based severity rules above. Record a concrete changed-code or
delivery defect when the gap breaks a required contract; keep preferences and
unsupported simplification suggestions advisory.

## Mixed application and test changes

When a diff contains both application and test changes, ask reviewers to
confirm that QA contributions are limited to tests and test-only support and
that developers own application changes, including agent-assisted changes.
Record this as a manual verification item. Determine ownership from evidence
and leave contributor roles unconfirmed when evidence is unavailable.

## Acceptable exceptions

Do not report existing legacy structure outside the change, justified patterns
required by integrations, mechanical documentation changes without behaviour
risk, or maintainability preferences without a concrete defect.

## Review output

Order findings by severity. Each finding must include its severity, concise
title, smallest useful line range, triggering scenario, impact, and practical
correction. Explicitly state when no qualifying findings exist, and separate
unverified assumptions from findings.
