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
