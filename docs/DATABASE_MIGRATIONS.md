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

### Selecting the applicable header

Every new Flyway migration, other than a generated baseline migration, must use the applicable header:

- An ordinary schema or data migration uses one file-level header at the start of the migration.
- A routine-only migration uses an embedded header immediately after `AS $$` for each stored procedure or function.
- A mixed migration uses one file-level header and an embedded header immediately after `AS $$` for each stored procedure or function.

Historical view migrations use inconsistent header formats and history. The rules in this section apply prospectively; do not edit earlier migrations solely to align them.

### Required header fields

Every file-level and embedded header must contain:

- `OPAL Program`.
- `MODULE`, identifying the migration file for a file-level header or the stored procedure or function for an embedded header.
- `DESCRIPTION`, stating the purpose and scope of the migration or routine.
- `CHANGE HISTORY`, with `Date`, `Author`, `Ticket`, and `Nature of Change` columns.

`Author` must identify the responsible human contributor. For agent-assisted
changes, use the human owner confirmed for the work, never `Codex` or another
agent name. Ask if that owner is unknown. Preserve trustworthy historical
attribution; this rule does not authorise rewriting applied migrations.

Do not add a manual `Version` field; the Flyway filename is the migration version. An embedded stored procedure or function header must also contain `PARAMETERS`, documenting every `IN`, `OUT`, and `INOUT` parameter in signature order. Update the parameter documentation whenever a parameter's signature or meaning changes. File-level headers, including headers for view migrations, do not contain `PARAMETERS`.

### Carry-forward history rules

For tables, columns, constraints, types and enums, indexes, sequences, and data changes, record only the current migration in `CHANGE HISTORY`; do not carry forward earlier object history. A newly created object starts with one current change row.

When a view, stored procedure, or function is replaced or recreated, carry forward its trustworthy object history from the latest authoritative migration or consolidated baseline and append one row for the new change. A new view, stored procedure, or function starts with one current change row.

Earlier Flyway migrations remain immutable. Never invent, reconstruct, renumber, or silently normalise missing or ambiguous history. Raise any history gap for review before finalising the new migration.

### Standard migration and view template

```sql
/**
 * OPAL Program
 *
 * MODULE      : <migration_filename.sql>
 *
 * DESCRIPTION : <concise purpose and scope>
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Ticket        Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * DD/MM/YYYY  <author>      <ticket>      <change summary>
 */
```

For a replaced or recreated view, place any trustworthy carried-forward rows above the new current change row.

### Stored procedure and function template

Place this embedded header immediately after the routine's `AS $$`:

```sql
AS $$
/**
 * OPAL Program
 *
 * MODULE      : <procedure_or_function_name>
 *
 * DESCRIPTION : <purpose and behaviour>
 *
 * PARAMETERS  : IN    <parameter_name>  - <meaning>
 *             : OUT   <parameter_name>  - <meaning>
 *             : INOUT <parameter_name>  - <meaning>
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Ticket        Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * DD/MM/YYYY  <author>      <ticket>      <change summary>
 */
```

Replace the sample parameter rows with one row for every parameter in the routine signature, retaining signature order. For a replaced or recreated routine, place any trustworthy carried-forward change rows above the new current change row.

Retain the blank comment lines shown in the template between `OPAL Program`,
`MODULE`, `DESCRIPTION`, `PARAMETERS` and `CHANGE HISTORY`, and before the
change-history column headings. Keep continuation lines within each section
together.

New Fines stored procedures use the common explicit outer exception
block. Preserve the embedded header above; the following separate body example
uses `NULL` only as a placeholder for the routine's declared database work:

```sql
BEGIN
    -- Perform the routine's declared database work.
    NULL;

EXCEPTION
    WHEN OTHERS THEN
        RAISE;
END;
```

Use this shape when amending an existing procedure under an agreed contract,
through a forward migration where its current definition is immutable. This
does not require retrofitting every historical procedure or function. See
[Exception messages and defaults](#exception-messages-and-defaults) for the
error and diagnostic contract.

## Safe schema changes

When an application and schema cannot change atomically, prefer expand, backfill, and contract sequencing. Preserve compatibility with the currently deployed application until the rollout no longer needs it.

Before writing a migration, assess lock duration, table rewrites, index creation, constraint validation, statement duration, and the volume of affected rows. Backfill and verify existing rows before making a column non-null or adding a restrictive constraint. Use explicit constraint and index names consistent with nearby maintained migrations. Keep each migration focused and avoid unrelated schema cleanup.

Every Flyway migration that creates a persistent table must include, in the same migration, a descriptive `COMMENT ON COLUMN` statement for every column in that table. A `COMMENT ON TABLE` statement is not required. This requirement applies prospectively; do not edit historical migrations or generated baseline migrations solely to add missing column comments.

## SQL readability

In `CREATE TABLE` definitions, use spaces to align column names, data types,
and `NOT NULL` clauses across the column block. For example, these column
definitions are an excerpt, not a complete table definition:

```sql
    business_unit_id        SMALLINT                         NOT NULL,
    business_unit_type      public.t_business_unit_type_enum NOT NULL,
```

Keep each `COMMENT ON COLUMN` statement, including its description, on one
physical line. Use spaces to align `IS` and the descriptions across the block:

```sql
COMMENT ON COLUMN public.business_units.business_unit_id   IS 'Primary key supplied by the authoritative Business Unit catalogue';
COMMENT ON COLUMN public.business_units.business_unit_type IS 'Area or Accounting Division';
```

Preserve authoritative comment wording exactly. Readability edits must not
change definitions or quoted text. Apply these conventions to new or safely
editable SQL; never rewrite an already-applied Flyway migration solely for
formatting. The [immutability rules](#immutability-and-forward-fixes) still apply.

Put each `INSERT` column and its corresponding `VALUES` expression on its own
line, in matching order:

```sql
INSERT INTO public.example_table (
    example_id,
    example_text
) VALUES (
    pi_example_id,
    pi_example_text
)
RETURNING example_id INTO po_example_id;
```

Preserve column/value order, literals, casts, mappings and `RETURNING` behaviour.
This convention applies to new or otherwise authorised SQL changes; formatting
alone never justifies rewriting committed migration history.

### Functions and stored procedures

Use the following conventions in new or safely editable routine SQL. Apply
them to both functions and procedures; do not reformat applied migrations.

- Use descriptive names so the code explains ordinary assignments and
  calculations. Follow established naming conventions and choose constant
  names that describe their purpose.
- Write PostgreSQL built-in function names in uppercase, for example
  `NOW()`, `TO_CHAR()`, `MAX()`, `MIN()`, `SUBSTRING()`, `LPAD()` and `CHR()`.
  Preserve the declared spelling of application-defined routines and quoted
  identifiers.
- Declare sequence bounds as named `CONSTANT` values and use those names in
  queries, comparisons and sequence resets. Prefer the same approach for
  other fixed business limits. Choose a type that preserves the value's
  meaning, including leading zeroes where significant; convert explicitly
  for numeric comparisons. Simple arithmetic increments need no artificial
  constants, and independent test expectations must not be derived from the
  production constants.
- Add short purpose comments before significant loops, query blocks and
  non-obvious branches or calculations. State what the block achieves first,
  then explain relevant mechanics or limits. For example, an allocation loop
  comment should describe inserting the allocation before explaining retry
  behaviour. Avoid narrating every statement or retaining commented-out
  debugging code.
- Put one blank line before a purpose comment when it follows executable
  statements. Keep consecutive comment lines together and keep the comment
  attached to the code it describes. No extra blank line is needed immediately
  after an indented block opening such as `BEGIN`, `ELSE` or `THEN`.
- Separate an `IF` block from preceding statements and from subsequent work
  with one blank line. If the block has a purpose comment, place the blank
  line before that comment rather than between the comment and the `IF`.
- Keep consecutive outer `END IF;` statements together. A single blank line
  after an inner block's `END IF;` can distinguish that completed sub-block
  from the remaining outer closures; do not space out every closing statement.
- Put one blank line between declarations and the routine's main `BEGIN`,
  before an `EXCEPTION` handler, and after `GET STACKED DIAGNOSTICS` before
  composing or processing the captured error details.
- Preserve the [routine header template](#stored-procedure-and-function-template)
  and its section spacing. These body-comment conventions supplement the
  required headers and [pgTAP scenario introductions](TESTING.md#pgtap-scenario-introductions).

### Exception messages and defaults

- New Fines stored procedures include the explicit outer
  `EXCEPTION WHEN OTHERS THEN RAISE;` block shown in the
  [body example](#stored-procedure-and-function-template). Preserve and rethrow
  existing failures unless a documented routine contract requires a deliberate
  translation. The standard block emits no additional routine-level log and
  does not reconstruct errors or maintain diagnostic-field allowlists.
- A bare `RAISE;` preserves the original SQLSTATE, message and diagnostic fields.
  Including a caught SQLSTATE only in replacement message text does not preserve
  its code: a new `RAISE EXCEPTION` defaults to `P0001`. For an agreed translation
  that retains the original code, set `ERRCODE` explicitly and preserve the
  diagnostic fields required by that contract. Use `GET STACKED DIAGNOSTICS`
  only for a justified additional operation.
- Unchanged rethrow does not sanitise PostgreSQL messages, details, hints or
  context. Replacing a sanitising wrapper with the common block changes the
  diagnostic exposure contract even when the SQLSTATE is unchanged. Record that
  change and verify caller response/log handling separately; do not claim that
  raw diagnostics have been stripped. Native database/server logging and errors
  during pre-entry parameter binding remain separate concerns.
- Backend services own safe contextual logging, transaction boundaries and
  run-status outcomes. Where context is needed, use only an agreed fixed routine
  name, operation label and SQLSTATE; never interpolate payloads, author values,
  free text, `SQLERRM`, details or hints into new contextual logs. Required caller
  response and logging coverage must be evidenced rather than assumed.
- `WHEN OTHERS` excludes cancellation and assertion failures, which propagate
  naturally. Do not replace them with a generic business error. A caught failure
  rolls back database writes within the exception block; this does not transfer
  ownership of the caller's transaction to the procedure. Sequence consumption
  can still leave gaps.
- Build deliberately new business-error messages with `FORMAT()`, using the
  routine name and failed operation plus only contractually required safe
  identifiers. Never turn a failure into a successful return. For a new business
  exception using the default `P0001`, omit `ERRCODE`; specify a condition or code
  when its documented contract requires another SQLSTATE. Keep tests explicit
  about the expected code and distinguish these errors from unchanged rethrows.
- Omit routine declaration clauses that only restate PostgreSQL defaults,
  including `VOLATILE`, `CALLED ON NULL INPUT` and `SECURITY INVOKER`, when
  omission preserves the approved effective behaviour. Preserve required
  non-default settings and verify the effective properties when replacing an
  existing routine.

The following terminal allocation-collision example is a deliberate,
contract-specific `P0001` exhaustion error after retrying a native collision.
It preserves the caught constraint and puts the underlying failure in its
message; it does not preserve the collision SQLSTATE as the returned error code
and is not a template for the common insertion-procedure handler:

```sql
GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;

v_error_message := FORMAT(
    'p_allocate_reference: allocation failed after five attempts; Reference = %s, BU = %s; %s: %s',
    v_number, pi_business_unit_id, SQLSTATE, SQLERRM);

RAISE EXCEPTION USING
    MESSAGE = v_error_message,
    CONSTRAINT = v_constraint;
```

This excerpt belongs inside the final-attempt exception handler; it does not
replace the retry loop. See PostgreSQL's
[exception diagnostics](https://www.postgresql.org/docs/17/plpgsql-control-structures.html#PLPGSQL-EXCEPTION-DIAGNOSTICS)
and [error-reporting syntax and defaults](https://www.postgresql.org/docs/17/plpgsql-errors-and-messages.html).

## Data migrations and environment scope

Use deterministic inserts and updates with precise predicates. For backfills or destructive data changes, define expected row counts and post-migration queries. Review sequences after inserting explicit identifiers or large seed sets.

Do not put secrets, credentials, tokens, PII, or production-derived records in migrations, fixtures, comments, logs, or evidence. Explain clearly why data belongs in `allEnvs` or in a named environment directory.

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
Choose assertions for the actual boundary the migration changes, such as a
constraint, routine result, privilege, or affected reference data. Record which
assertions cover fresh and predecessor paths. Justify any path or direct database
assertion that does not apply. Record locations outside the exercised configuration
as unverified when they are relevant.
Record cleanup and whether the command failed on assertion errors. A persistent
Compose database and a passing application integration test establish only
the scenario each actually exercised.

### DB-01 fresh-database contract

Use an empty, disposable PostgreSQL instance for each configuration under test.
Record its PostgreSQL and Flyway versions, selected locations, applied versions,
validation result, assertion result, and cleanup. Verify a repeat migration is
a no-op where applicable. A Compose service backed by an existing volume is a
local development target.

### DB-03 upgrade-path validation

Derive the predecessor from the intended comparison revision and active
migration locations in Flyway's numeric version order. A predecessor can differ
by environment. Verify committed migration paths and contents, globally unique
versions, and append-only selected history before relying on replay. Apply the
candidate on the same disposable target as the predecessor and verify changed
behaviour and preservation of relevant pre-existing state.

Maintenance automates registered predecessor and comparison-parent replay. Fines
uses the current procedure in [Testing](TESTING.md#database-migration-validation).
Record the actual predecessor, candidate, locations, selected assertions, and
unverified locations. Where automated replay is required, record the
[tooling prerequisite](CONTRIBUTING.md#required-prerequisite-delivery) until the
corresponding test has executed successfully.

### DB-04 migration-specific boundary contract

Every migration must declare the database contract it affects and the direct
PostgreSQL assertions needed to prove that contract. The declaration belongs
with the migration-focused test or specification described in
[Testing](TESTING.md#db-04-pgtap-test-placement).

Select only the categories relevant to the actual migration:

- Flyway state or version when the migration needs a migration-specific check.
- Schemas and database objects.
- Columns, types, defaults, and nullability.
- Primary, unique, foreign, and check constraints and their keys.
- Indexes.
- Views.
- Database comments.
- Privileges and ownership.
- Routines and their direct SQL outcomes, including the
  [DB-06 contract below](#planned-db-06-stored-procedure-responsibility-contract)
  for stored procedures.
- Affected reference or business data, including expected row outcomes.

Do not require every category for every migration or add assertions for
unaffected behaviour. If no direct boundary assertion is required, state
`No migration-specific boundary assertions required` and justify why.

For each selected assertion, state whether it applies to the fresh DB-01 path,
the DB-03 upgrade path, or both. A non-applicable path requires a documented
reason. Execute assertions directly against PostgreSQL rather than through
Spring, backend repositories, or backend integration-test fixtures.

Follow [Fines database testing](TESTING.md#routine-suites-and-framework-gaps)
for current mechanics and the [pgTAP suite layout](TESTING.md#pgtap-suite-layout)
for new suites as the runner is adopted.

### Planned DB-06 stored-procedure responsibility contract

DB-06 owns the responsibility boundary for stored procedures introduced or
changed by migrations. A stored procedure performs its declared database work
and propagates a PostgreSQL exception when that work cannot complete, whether
native or deliberately raised under the error contract below. It must not
commit, roll back, or otherwise own a transaction boundary, and it must not
create or update run-status records. The calling backend service owns the
transaction boundary and the run-status lifecycle; this guide does not
prescribe the backend implementation mechanics. Record any required backend or
status-persistence change as separate work outside this database workstream.

New Fines procedures include the
[common explicit exception block](#exception-messages-and-defaults). Existing
procedures adopt it when their contract is amended through the appropriate
forward migration; do not retrofit immutable history. The handler propagates
failure and retains original error codes without taking ownership of backend
transaction or publication outcomes.

Keep a lightweight record-at-a-time insertion helper focused on its declared
mapping, allocation, integrity, insertion, and output contract. Collection
iteration, optional-element selection, and publication-wide orchestration or
completeness checks belong to an identified caller or a separately scoped
orchestration routine. Document that boundary before adding those
responsibilities to a helper. A database orchestration routine still does not
own the backend transaction or run-status lifecycle.

The contract for each introduced or changed procedure must document:

- Inputs and input validation, including the ownership evidence below.
- Outputs or result shape.
- Affected-row scope and other database side effects.
- SQLSTATE and error behaviour.
- Locking and concurrency expectations.
- Retry and idempotency expectations.

The migration ticket must identify the impact on each relevant part of this
contract and map it to the applicable DB-04 migration-specific assertions.
Planned direct PostgreSQL checks for the procedure-side outcomes are described
in [Testing](TESTING.md#planned-db-06-procedure-side-testing). DB-01 owns that
suite's lifecycle, DB-03 owns approved predecessor and row-dependent scenarios,
and DB-10 owns reusable assertion mechanics and evidence formatting.

Collect evidence proportionate to the change:

- Apply the selected locations to a fresh PostgreSQL database.
- Upgrade a representative existing schema when prior data or objects affect the change.
- Run `flywayValidate` against the intended target configuration.
- Execute the applicable DB-04 direct PostgreSQL assertion declaration,
  including error and empty outcomes where relevant.
- Record exact commands, target type, selected locations, results, and reasons for skipped checks.
- Never claim a shared environment or deployment was validated unless it actually was.

#### Validation ownership and integrity

For each proposed validation rule, record its authoritative requirement source
and revision or confirmed decision, its enforcement owner, and verification
evidence that the owner enforces it at the required point in the workflow.
Distinguish implemented coverage from intended or pending coverage. A rule in
design collateral establishes a requirement; its presence alone does not assign
that rule to the procedure.

Detailed request formatting, completeness, JSON-shape, and whitespace checks
may belong to backend or UI validation, or deliberately form part of the
procedure's contract. Agree that boundary using the actual supported callers.
Do not remove required checks on unverified claims of UI/backend coverage or on
another service's precedent. Verify enforcement for the actual Fines callers.
Record unresolved ownership or coverage as a gap before claiming completion.

Selector-driven mapping integrity remains database-owned when unused or
conflicting members would otherwise be discarded. Distinguish omission from
a supplied JSON null, empty object or other value, and reject unused groups
before allocation. Detailed selected-group completeness, formatting and field
validation remain upstream-owned; this guard does not establish backend coverage.

Use existing PostgreSQL type, nullability, primary-key, unique, foreign-key, and
check constraints for integrity they already enforce. Justify any duplicate
existence precheck against the required semantics and error contract. Retain
protection that those constraints do not provide, including:

- Required Party classification and valid pairings of references; separate
  foreign keys do not prove these relationships.
- Supplied-code resolution: a supplied but unresolved code must not silently
  become a nullable identifier merely because the resulting foreign key accepts
  null.
- Polymorphic target integrity, such as a Notes target without a foreign key;
  retain target validation unless an evidenced alternative is agreed.
- Declared row scope, cardinality, allocation, and output guarantees. Do not
  silently discard conflicting or unused supplied data during mapping.

Justify each explicit lock using the caller's actual transaction lifetime,
isolation assumptions, and a supported concurrent deletion, key-change, or
other competing operation. State the interval and outcome it protects and map
that scenario to verification evidence or an explicit framework gap under
[Routine suites and framework gaps](TESTING.md#routine-suites-and-framework-gaps).
A lookup or insertion-window lock does not establish permanent referential
integrity. Apply this validation and locking guidance to functions where
applicable.

#### Native errors and deliberate exceptions

Native PostgreSQL constraint, type, or conversion failures may satisfy the
expected error contract without an additional precheck or replacement error;
the common outer procedure handler rethrows those failures unchanged. For every
deliberate precheck, newly raised exception, or SQLSTATE translation, explain what
required semantic protection, diagnostic, or compatible caller behaviour it
adds beyond existing constraints and native propagation. Consider concurrent
changes when assessing a precheck; it does not replace the constraint.

Record the failure condition, evidenced SQLSTATE and relevant diagnostic
context, including constraint identity where callers rely on it. Preserve
compatible errors and useful diagnostics; do not swallow failures or turn them
into successful results. The mandatory common handler does not require
duplicating table constraints or translating each native failure. Do not
invent a universal error-code scheme. An intentional incompatible error change
needs an explicit contract and delivery sequence, together with direct
PostgreSQL evidence for the
affected outcomes.

## Routine LLD documentation

When the ticket requires a function or procedure LLD, document the delivered
contract from implementation and verified evidence. These requirements are
self-contained; another service or agent-context checkout is not required.
Use a concise purpose-based page title and reuse the matching page under the
selected Functions or Procedures parent. Preserve unrelated content and fresh
user edits; a style preference does not justify a duplicate or relocation.

Start with References containing the delivered ticket and relevant design
collateral, then one Overview and Scope covering purpose, routines, callers,
and ownership. Distinguish design-intended callers from inspected call sites.
Keep implementation revisions, dependency delivery, validation, deployment,
and recovery evidence in the handoff. Closely related routines may share a page;
give each its own named section, placing helpers before callers and linking
existing descriptions rather than duplicating them.

For each routine, include:

| Section | Required evidence |
| --- | --- |
| Input / Output Parameters | Schema-qualified signature in parameter order, defaults, IN/OUT/INOUT modes, and effective PostgreSQL types where declared syntax differs. State accepted inputs, required/optional and null behaviour, and exact outputs or return shape. Describe a procedure's CALL/OUT/INOUT contract without inventing a function RETURNS clause. |
| Database Dependencies | Tables, sequences, types, and called routines, with direct reads/inserts/updates/deletes, affected-row scope and counts where known, and helper/caller relationships. Distinguish indirect constraint/default effects; state explicitly when a pure calculation helper affects no records. |
| Logic and Workflow | Ordered work, calculations, decisions, loops, retry bounds and restart points. A simple calculation helper may use clear logic and an implementation-derived worked example. Record diagram applicability and its reason for every routine in the handoff. |
| Error Handling | Conditions and their results or evidenced SQLSTATEs, distinguishing null results, deliberate exceptions, retries/exhaustion, and unchanged native propagation. Do not invent catches, codes, or retries. |
| Performance Considerations | Evidenced work, record access, scans, locks, and contention. Separate code-based implications from measurements; do not claim latency, index use, scalability, or guarantees without evidence. |

Document backend ownership of transaction boundaries and run-status updates
where relevant. Explain implemented exception-block rollback or retry behaviour
without presenting it as ownership of the caller's transaction. Surface
conflicting design and implementation evidence in the handoff.

Check that the documented common handler, SQLSTATE, diagnostic exposure and
validation owner match the delivered implementation. Distinguish original
error codes from codes appearing only in message text and evidenced backend
validation from a planned dependency. Record the applicable affected/full
predecessor evidence in the handoff rather than treating fresh installation as
proof of every boundary.

Use a workflow diagram when branches, loops/retries, multi-step database work,
or orchestration benefit from it. Keep labels and paths readable and show
relevant native/error exits, retry bounds, and the correct restart point.
Preserve editable logical source alongside the render where practical. For
every diagram used, render and visually inspect the actual output at its
intended reading size for clipping, overlaps, labels, and path destinations.
Separately compare decisions, branches, loops, helper calls, record operations,
returns, and failure exits against the implementation. Record both checks and
their results. If either check is unavailable, retain the draft and identify the
missing evidence; do not claim the diagram is validated or publication-ready.

When the exact LLD Acceptance Criterion requires publication, prepare a
reviewable draft and ensure authorization covers the target pages and change
scope. Reuse approval already given for that scope. Discover existing pages
before creating a missing child, and resolve ambiguous targets or material
evidence conflicts before the affected write. Read fresh page content, title,
parent, and version immediately before editing; apply only scoped changes and
use version checks where available. On conflict, reread and reconcile. After an
uncertain save or create, read back or rediscover before retrying.

Read back persisted content through an approved authenticated route. Verify
the target title/parent, covered routines, references and helper order,
signatures/effective types, outputs, record effects, errors, and preservation of
unrelated content against the reviewed draft. Verify any saved diagram's
attachment/media reference resolves to the intended image and renders legibly,
including editor media identity and collection where applicable. Record saved
URLs, versions when exposed, per-page results, and unavailable checks accurately.
A clicked Save button, API timeout, or local draft is not publication evidence. Assess
the exact ticket LLD Acceptance Criterion against verified saved-page coverage
separately from the wider Definition of Done; do not claim publication complete
while required readback or diagram checks are missing.

## Release and recovery evidence

Record target environments and selected locations, deployment order, and compatibility with the current and incoming application versions. Include expected affected rows, duration, locking, downtime, and post-migration checks.

Distinguish rolling back application code from recovering database state. After an applied migration, use a forward-fix migration unless an approved restore or recovery plan is required for possible data loss.

## Agent and reviewer checklist

- Confirm ownership and environment scope are understood.
- Confirm the version is unique across the complete tree and has been rechecked against the target branch.
- Confirm no applied migration was modified.
- Confirm compatibility, locking, duration, data volume, and sensitive-data concerns were assessed.
- Confirm the common procedure handler, preserved SQLSTATE, diagnostic exposure
  and validation ownership agree with the implementation and caller evidence.
  A code appearing only in replacement message text is not preserved SQLSTATE.
- Confirm fresh-database and upgrade-path validation were considered.
- Confirm required affected/full predecessor evidence records the actual
  selected boundaries; disclose pending backend validation and response/log
  dependencies without claiming those checks have moved successfully.
- Confirm each changed database contract maps to a created or updated
  database-owned SQL suite, an unchanged suite with sufficient coverage, or a
  justified DB-04 no-assertion exception. Follow the
  [pgTAP suite layout](TESTING.md#pgtap-suite-layout) for new pgTAP suites.
- Verify applicable tests through the current [Fines SQL workflow](TESTING.md#current-fines-sql-verification)
  or the Fines pgTAP runner when delivered. Record any missing prerequisite.
- Confirm exact evidence, skipped checks, and recovery implications were recorded.
