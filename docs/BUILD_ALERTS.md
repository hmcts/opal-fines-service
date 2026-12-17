# Build alerts

The [master build workflow](../.github/workflows/teams-master-alert.yml) reports
completed Jenkins master builds to the Opal Teams Builds channel. The Alerts
channel receives every failed or aborted master result, including rebuilds of
unchanged code, and the latest green recovery. Recovery cards show `RECOVERED`.
A consecutive failed result shows `NOT FIXED` for both rebuilds and new commits.
Aborted builds show `ABORTED`. A late failure or abort is labelled as an
older build if a newer master build has already completed. Set the repository
variable `OPAL_MASTER_ALERT_REPORT_ALL_BUILDS=true` to send every completed
master result to Alerts as well. A missing or invalid value behaves as `false`.

The [nightly Jenkins job](../Jenkinsfile_nightly) sends its final result through
a separate GitHub `repository_dispatch` event. The
[nightly workflow](../.github/workflows/teams-nightly-alert.yml) reports each
result to the Opal Nightly Builds channel. Regular master commit status is
reported separately.

Cards show **Build time** on its own line below the result when timing is
available. Master timing uses the first running status and the final result
for the same Jenkins build number. Nightly timing comes from Jenkins when it
sends the result. A missing duration leaves the rest of the card available.

The Actions require each Teams Workflows webhook URL in its corresponding
repository secret.

- `OPAL_MASTER_ALERT_TEAMS_WEBHOOK`
- `OPAL_MASTER_BUILDS_TEAMS_WEBHOOK`
- `OPAL_NIGHTLY_BUILDS_TEAMS_WEBHOOK`

The nightly dispatch uses the GitHub credential established by the Jenkins
pipeline. If checkout or credential setup fails before that point, Jenkins logs
that the result could not be dispatched. When an alert is missing, check the
Jenkins result and matching GitHub Actions run. If the Action reports webhook
delivery, check the Teams workflow run to confirm the card appeared.

## Opal PR backlog

The [backlog workflow](../.github/workflows/teams-renovate-backlog.yml) runs
daily at 14:17 London time. It reads public GitHub PR lists across 13 Opal
repositories, including Opal Frontend and RM Frontend, and posts one card to
the manager-facing Teams channel. Each repo with open PRs or recent Renovate
activity gets a section showing its total open PRs, open Renovate PRs, and
how many Renovate PRs were opened and merged since yesterday at 14:17 London
time. Activity is counted from GitHub timestamps up to today's 14:17 cutoff,
or the current time for an earlier preview. An update opened and merged in the
same window counts in both figures. Open Renovate PRs are linked oldest first.

Set `OPAL_RENOVATE_BACKLOG_TEAMS_WEBHOOK` in Fines Service to the Teams
Workflows webhook URL for that channel. Runs without this secret produce a
GitHub Actions summary. To preview the report on demand, run **Report Opal PR
backlog to Teams** with **Post the card to Teams** unchecked. Select that
option to send a manual test once the secret is configured. Webhook acceptance
appears in the Actions log. Confirm delivery in Teams or the flow run history.

A partial report identifies unavailable repository results or activity counts.
If the full card exceeds 28 KiB, Teams receives the counts and repository links.
The Actions summary still lists every open Renovate PR from successful lookups.

## Opal PR and branch review reports

Two reports run daily in Fines Service using London time.

| Workflow | Time | Coverage |
| --- | --- | --- |
| [Report long-running Opal PRs to Teams](../.github/workflows/teams-long-running-prs.yml) | 09:47 | Human-authored open PRs at least 30 days old across the eleven Task 2 repos, Opal Frontend and RM Prototype. The card includes the PR author, days open and time since the last commit. |
| [Report stale Opal branches to Teams](../.github/workflows/teams-stale-branches.yml) | 15:47 | Branches in the eleven Task 2 repos with tips at least 30 days old that still need owner review. It links the branch and its PR when available and reports why it was selected. |

Both workflows use the repository secret `OPAL_REVIEW_DIGEST_TEAMS_WEBHOOK`.
Set it to the existing review cards' Teams Workflows webhook when the hosted
reports are ready to post. Until the secret is configured, scheduled runs
produce a GitHub Actions summary. Run either workflow manually with
**Post the card to Teams** unchecked to preview its current results. To confirm
delivery after a send, check the Teams channel or the Power Automate run.

The branch report checks which tips are already on the default branch and
looks up PR history for stale candidates. It excludes branches linked to open
PRs, environment branches, Renovate branches and Russell's work. Failed
repository lookups are listed explicitly. A card over 28 KiB shows repository
counts and links to the full Actions summary.
