# Contributing

This document is the canonical contribution workflow for this repository. Use
the [Common Definition of Done](COMMON_DEFINITION_OF_DONE.md) before handing
work over for human review, together with each applicable
[Backend](BACKEND_DEFINITION_OF_DONE.md) and
[Database](DATABASE_DEFINITION_OF_DONE.md) supplement. See the
[guidance adoption cutoff](../AGENTS.md#guidance-adoption-cutoff) for applicability.

## Design and planning evidence

Repository standards apply before a design or implementation plan is approved,
and again before execution. Read the applicable implementation, testing,
database, OpenAPI, review, and Definition of Done guidance for the affected
scope. Generic skill templates do not replace these requirements.

Reconcile the ticket and applicable Acceptance Criteria, or the agreed
outcomes for authorised work without a ticket. Confirm decisions, source
revisions, and the intended implementation baseline. Record the inspected
revisions and relevant dirty state, distinguish the current checkout from any
separately inspected foundation, and identify material changes since the
preceding context, design, or plan. Read-only context collection retains its
own evidence boundaries. Assess current application-code drift during design
and planning.

For supplied Jira, TDIA and LLD exports, record the source and revision and
check the relevant tables, linked specifications and diagrams. Record how any
missing material affects the decision and continue independent work. When
drafting an LLD update, use the current section structure and identify the
affected sections, supporting evidence and decisions still pending.

Carry requirements and unresolved conflicts into each subsequent artifact.
Record the old and current requirement, its source, and the agreed resolution
or outstanding decision. An earlier readiness result, approved design, legacy
test suffix, or maintained example does not establish current compliance or
authorize an exception to repository standards. Reconcile conflicting ticket
requirements explicitly before implementing the affected work.

For each applicable Acceptance Criterion, agreed outcome and material
repository requirement, identify the design decision, implementation task,
planned verification, and delivery evidence. Confirm that the available
tools can execute the proposed checks.
Follow [routine testing and tooling gaps](TESTING.md#routine-suites-and-tooling-gaps)
for database coverage; unsupported required checks remain explicit unmet
requirements.

Identify the agreed scope and delivery owner for API or backend work discovered
during database planning. Track separately owned dependencies and consumer
alignment without silently expanding the database ticket or assuming upstream
validation exists. A comparable service provides precedent, not authority for
different domain behaviour.

Design and plan self-review must check current source evidence and applicable
repository standards as well as internal consistency and spec coverage. Carry
the same evidence and constraints into delegated review and implementation
briefs, including when work moves to another worktree.

### Required prerequisite delivery

When a mandatory capability or separately owned change is unavailable, include
a concrete enabling task within the authorised scope or link a delivery work
package. Keep shared framework, routine and consumer work independently
reviewable; a dependency does not automatically expand the selected ticket.

For each prerequisite, record:

- The affected Acceptance Criterion or repository requirement, required
  scenario, current capability and evidenced gap.
- The responsible delivery role, actual assignment status, and work-package
  reference/revision. Do not invent a person, ticket key or completed agreement.
- The deliverables, scope and interface contract. Distinguish existing supported
  interfaces from proposed ones that must be implemented and verified first.
- The consuming work's integration tasks, owner and delivery order, including
  what may progress independently and what depends on the prerequisite.
- The prerequisite's acceptance checks and the consumer's required execution
  evidence. Capability delivery alone does not verify the consuming criterion.

If the enabling package or a necessary scope decision is absent, identify the
outstanding planning work and state that the full delivery plan is blocked.
Independent authorised work may still progress. A design or bounded routine
plan can be reviewed with these gaps visible, but must not be presented as an
executable route to complete all Acceptance Criteria. An owner label and a
statement to await future support are insufficient to close that planning gap.

Reuse a shared enabling package across its consumers rather than designing a
new framework per ticket. After delivery, reconcile the actual revision and
supported interfaces, execute each consumer's required checks, and replace
only the resolved dependency with its evidence. Proposed commands and a
successful plan review do not establish implementation or verification
completion; the applicable Definitions of Done still govern handoff.

## Planning files and worktrees

Before creating an isolated worktree, record the target repository and verified
base revision. Carry the approved scope, requirements, and unresolved decisions
into the new worktree. Preserve unrelated changes in the original checkout.

Keep working drafts outside tracked paths. Use a local location outside the
checkout when a path is not ignored. Keep durable design decisions in reviewed
documentation where the ticket calls for it. Preserve already tracked plans and
specifications. Set up credentials through the approved local environment
workflow without copying secrets into tracked files or review evidence.

## Branches

Use the Jira key as the branch identifier for ticketed work, for example
`PO-1234`. An execution environment may require a namespace, such as
`codex/PO-1234`. Use short kebab-case names for non-ticket maintenance.
Follow the [branch safety rules](../AGENTS.md#critical-master-protection-and-branch-upstream-safety)
when creating, pulling, or pushing branches.

## Commits

Use Conventional Commits with the format
`<type>(<optional-scope>): <imperative summary>`.

Accepted types are `feat`, `fix`, `test`, `docs`, `refactor`, `chore`, and
`ci`. Keep the subject to a maximum of 72 characters and never include
sensitive information in a commit message.

### Preparing a branch to push

For a PR targeting `master`, use this process for the first push and each
subsequent amendment. Follow the branch safety rules for push authorisation
and destination.

1. Fetch the latest `origin/master` and the destination branch if it already
   exists. Compare the fetched branch with your local history and incorporate
   any outstanding changes from others into the PR before rewriting the branch.
2. Rebase the local branch onto the fetched `origin/master`.
3. Squash the combined PR diff into one commit, including any incorporated
   changes from others. Write a concise, meaningful commit message for the
   complete change and discard duplicate or work-in-progress messages. Include
   a short body when it explains a decision the subject cannot capture.
4. Check that `git log origin/master..HEAD` shows one commit and that
   `git diff origin/master...HEAD` matches the intended PR. Repeat any checks
   affected by the rebase. If the push rewrites a published branch, bind the
   lease to the exact remote tip you reviewed with
   `--force-with-lease=<destination-ref>:<expected-sha>`. If the lease is
   rejected, fetch and review the new commits before retrying.

## Pull requests

Keep pull requests focused on the agreed scope. For ticketed work, include a
Jira link and map each delivered Acceptance Criterion to its implementation and
verification evidence. For authorised work without a ticket, explain why
there is no ticket and map each agreed outcome to its implementation and
verification evidence. Include testing evidence and a security assessment,
along with any breaking, migration, configuration, compatibility, deployment,
or operational impact.

## Testing evidence

Record the exact commands and results, the environment used, and manual
scenarios exercised. For every relevant check not run, record the reason, the
scenario, the setup needed to execute it, and the expected result. Include
operational evidence where it is relevant to the change.

## Review and QA

Complete the repository-required agent review before handoff. Technically
validate agent and human feedback, resolve validated blocking findings, and
repeat verification affected by review changes. At least two reviewers must
approve before merge. Obtain QA sign-off where the ticket or release process
requires it.

For mixed application and test changes, record the
[manual QA ownership check](CODE_REVIEW_GUIDELINES.md#mixed-application-and-test-changes).

For programme-level backend delivery requirements, see the
[Opal Backend Definition of Done](https://tools.hmcts.net/confluence/spaces/PO/pages/1904121384/Definition+of+Done+%E2%80%93+Backend+BE+Tickets).
Raise any conflict between programme and repository guidance explicitly.

## Pull request template

Use the following headings and checklist when preparing a pull request; they
match [the GitHub pull request template](../.github/PULL_REQUEST_TEMPLATE.md).

### Jira link

Provide the Jira key and link, or explain why this work has no Jira ticket.

### Change description

Describe the change and map each applicable Acceptance Criterion or agreed
outcome to its implementation and verification evidence.

### Testing done

List exact commands and results, manual scenarios, environment, and checks not
run with their reasons.

### Human verification and limitations

For each check requiring a human or unavailable environment, account,
permission, or specialist tool, list the scenario, required setup, and expected
result. Disclose known limitations, assumptions, and non-blocking follow-up
work.

### Breaking change

State any breaking, migration, configuration, compatibility, deployment-order,
rollout, rollback, or operational impact.

### Security Vulnerability Assessment

Describe the security assessment and any CVE suppressions with their rationale.

### Checklist

- [ ] Applicable Acceptance Criteria or agreed outcomes are addressed and mapped to evidence.
- [ ] Commits follow the contribution convention.
- [ ] Documentation is updated where needed.
- [ ] Tests cover the affected behaviour where needed.
- [ ] For applicable database changes, record DB-04 evidence from a SQL suite
  or a repeatable direct PostgreSQL check for a small migration, or justify
  a no-assertion decision. Include applicable fresh and upgrade results and
  any unverified scenarios.
- [ ] Testing evidence is complete, including relevant checks not run.
- [ ] Human-only verification, limitations, assumptions, and follow-up work are disclosed.
- [ ] Agent review is complete, blocking findings are resolved, and affected checks were repeated.
- [ ] A security assessment is included.
- [ ] Breaking changes are described.
- [ ] Flyway, configuration, deployment, or operational impact is described.
- [ ] Sensitive-data handling has been reviewed.
