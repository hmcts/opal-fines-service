# Repository instructions

Opal Fines Service is a Java 21 Spring Boot service for managing fines,
accounts, enforcement, and financial operations in Opal and Legacy modes.

The default local port is `4550`. The configured management endpoints
include `/health` and `/prometheus`.

## Guidance adoption cutoff

The repository guidance and Definitions of Done introduced by PR #2705 take
effect when it merges. Apply them to pull requests opened after the merge,
including the new migration-header format and DB-04 evidence rules. Pull
requests already open at that point continue under their previously agreed
standards and scope.
[Guidance PR #2705](https://github.com/hmcts/opal-fines-service/pull/2705)

## CRITICAL: Master protection and branch upstream safety

- Never push, merge, or commit directly to `master`.
- Never run a plain `git push` or use an IDE or GUI "Sync Changes" operation.
- Before any pull or push, verify the current branch and its upstream with
  `git branch --show-current` and `git rev-parse --abbrev-ref '@{upstream}'`.
- If a feature branch tracks `origin/master`, stop immediately. Do not pull,
  push, or sync until the upstream configuration is corrected.
- Create feature and stacked branches with `--no-track`.
- A pull-request base does not require the local branch to track that base
  branch.
- Push only when explicitly requested, using a fully specified destination
  whose branch name matches the local branch.
- Follow [Preparing a branch to push](docs/CONTRIBUTING.md#preparing-a-branch-to-push)
  before each authorised push of a branch targeting `master`.
- Never push a feature branch to `refs/heads/master`.

## Before design, planning, or implementation

- Read the ticket and Acceptance Criteria when present.
- Inspect `git status` and preserve unrelated work.
- When branch creation is part of the workflow, use a dedicated branch as described in [docs/CONTRIBUTING.md](docs/CONTRIBUTING.md).
- Read the applicable guidance before proposing a design or producing an implementation plan, as well as before implementation: [docs/REPO_GUIDELINES.md](docs/REPO_GUIDELINES.md) for implementation standards, [docs/TESTING.md](docs/TESTING.md) for testing, [docs/DATABASE_MIGRATIONS.md](docs/DATABASE_MIGRATIONS.md) for database and Flyway work, [docs/CONTRIBUTING.md](docs/CONTRIBUTING.md) for contribution and planning evidence, and [docs/CODE_REVIEW_GUIDELINES.md](docs/CODE_REVIEW_GUIDELINES.md) for review.
- Before adding tests, check what the existing tests already prove. Use
  [Choosing test coverage](docs/TESTING.md#choosing-test-coverage) to decide
  what to update and whether a new case is needed.
- When adding or changing integration tests, follow
  [Integration context groups](docs/TESTING.md#integration-context-groups).
  Reuse shared mocks, spies and properties; add overrides only when the
  behaviour under test requires them.
- Follow [Design and planning evidence](docs/CONTRIBUTING.md#design-and-planning-evidence). Check designs and plans against current ticket evidence, the intended implementation baseline, repository standards, and the applicable Definitions of Done; matching a previous spec alone is insufficient. Preserve unresolved conflicts rather than inventing an exception or silently expanding scope.
- For routine LLD work, follow [Routine LLD documentation](docs/DATABASE_MIGRATIONS.md#routine-lld-documentation), including the distinction between a local draft and verified publication.
- For OpenAPI work, read [docs/OPENAPI_GUIDELINES.md](docs/OPENAPI_GUIDELINES.md) before adding or moving schemas. Preserve its ownership and generated-name conventions, and verify both bundled and generated output.

## Always

- Keep changes focused, preserve behaviour, follow nearby maintained patterns, and avoid speculative abstractions and unrelated refactors.
- Never add secrets, credentials, tokens, or PII to code, configuration, logs, comments, fixtures, evidence, or tests.
- Treat applied and base-branch Flyway migrations as immutable. Follow the
  [Fines PR version-allocation workflow](docs/DATABASE_MIGRATIONS.md#naming-and-version-allocation).
- Add or update relevant tests and documentation. Follow the
  [DB-04 evidence rules](docs/DATABASE_MIGRATIONS.md#db-04-migration-specific-boundary-contract)
  for migration boundary checks.
- Do not change dependencies unless required.
- Do not force-add ignored files with `git add -f` or `git add --force` unless the user explicitly approves adding that specific file.
- Keep new Superpowers working drafts local. Use a location outside the
  checkout unless the chosen path is already ignored. Preserve existing
  tracked design and plan history. Follow [Planning files and worktrees](docs/CONTRIBUTING.md#planning-files-and-worktrees).

## Agent execution

- Match the work to the request. For questions and reviews, investigate and report; for implementation requests,
  carry the authorised change through verification and handoff.
- Preserve the task's objective, constraints, decisions, and approvals across follow-up messages. Treat new input as
  clarification unless the user clearly changes direction.
- For ticket and design evidence, use the repository and materials supplied by the requester. Jira and Confluence
  lookups and connector discovery, suggestions, or installation are outside the repository workflow.
- Use only Jira ticket keys explicitly supplied by the requester, including story and epic keys. When a required key
  or other evidence is missing, record what is pending and continue the work that can proceed.
- Keep agent outputs local, including LLD drafts, ticket text, PR drafts, and verification evidence. Publication is a
  manual handoff. Where an acceptance criterion requires publication, record that criterion as pending until the
  requester supplies evidence of publication and any required verification.
- Make reasonable assumptions for routine, reversible choices within scope. Ask when the answer would materially
  affect correctness, scope, risk, or an external commitment.
- Do not request approval already provided in the conversation unless the proposed action or its consequences
  materially change.
- When a decision is needed, complete independent, authorised work first and present a concrete recommendation
  with the relevant trade-offs.
- Explicit user instructions take precedence over task-specific skill guidance. Before pausing at an applicable
  approval gate, check whether the user has already approved the specific decision or action that the gate covers.
- If skill guidance causes a pause or changes the approach, link to the exact instruction, explain its relevance,
  and distinguish an explicit requirement from your interpretation.
- Run checks proportionate to the change and complete repository-required verification. Repeat or broaden checks
  only when changes, failures, or unresolved concerns justify it.

## Commands

- `./gradlew test`
- `./gradlew integration`
- `./gradlew build`
- `./gradlew functional`
- `./gradlew functionalLegacy`
- `./gradlew smoke`
- `./gradlew jacocoTestReport`
- `./gradlew checkstyleMain`
- `./gradlew bootTestRun`
- `./gradlew run`

See [Testing](docs/TESTING.md) for suite semantics and [Local Development](docs/LOCAL_DEVELOPMENT.md)
for Docker, Testcontainers, and shared infrastructure. For Java changes, run the
relevant tests and `./gradlew checkstyleMain` unless the user explicitly asks to
skip it. For cross-cutting changes, run `./gradlew integration` or verify startup
with `./gradlew bootTestRun`, according to the changed behaviour.

## Code review rules

Use both [docs/CODE_REVIEW_GUIDELINES.md](docs/CODE_REVIEW_GUIDELINES.md) and [docs/REPO_GUIDELINES.md](docs/REPO_GUIDELINES.md). Report concrete changed-code defects using the smallest useful ranges and impact-based severity. Treat preferences as advisory feedback rather than findings.

## Task-specific workflows

Follow [Database migration validation](docs/TESTING.md#database-migration-validation)
for standalone SQL tests and migration checks.

For stored procedures, follow the canonical [exception contract](docs/DATABASE_MIGRATIONS.md#exception-messages-and-defaults) and [validation ownership guidance](docs/DATABASE_MIGRATIONS.md#validation-ownership-and-integrity).

Use an available task-specific skill when its description matches the requested work.

Repository standards apply whether or not a relevant skill is available,
including during skill-based brainstorming, design, planning, execution, and
review. Keep service-specific policy in the tracked repository guidance rather
than relying on edits to ignored installed skill copies.

Respect a context-collection skill's read-only evidence boundaries; reconcile
current application-code drift during design and planning. Delegated tasks and
worktrees must retain the target repository, applicable guidance, approved
scope, and unresolved conflicts in their task context.

## Verification and handoff

- Review the final diff and run proportionate checks.
- Report exact commands and results, and list checks not run with reasons.
- Record configuration or migration implications.
- Do not claim unverified external steps.

## Definition of Done

Before handoff, work covered by the [adoption cutoff](#guidance-adoption-cutoff)
must satisfy the repository's authoritative
[Common Definition of Done](docs/COMMON_DEFINITION_OF_DONE.md). A change that
affects backend or application concerns must also satisfy the
[Backend Definition of Done](docs/BACKEND_DEFINITION_OF_DONE.md), and a change
that affects database concerns must also satisfy the
[Database Definition of Done](docs/DATABASE_DEFINITION_OF_DONE.md). A mixed
backend and database change must satisfy all three.

A change may use the Common Definition of Done on its own only when it affects
neither backend/application nor database concerns. File category must not be
used to exclude a supplement. If a change affects either area, every relevant
supplement is mandatory, including for documentation, build or dependency
management, CI/CD, Docker, Helm, and repository-tooling changes.

Every applicable agent-executable criterion must pass, and every item marked
**Not applicable** must have a recorded reason. If an applicable criterion
remains unmet, report **Not Agent Complete** with the unmet criterion and
required remediation; do not claim the work is ready for human review.
