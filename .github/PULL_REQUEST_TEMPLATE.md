### Useful links

**Environment guide**
https://hmcts.atlassian.net/wiki/spaces/PO/pages/407109813/GitHub+preview+PR+environment
**Definition of Done**
https://tools.hmcts.net/confluence/spaces/PO/pages/1904121384/Definition+of+Done+%E2%80%93+Backend+BE+Tickets

### Jira link

<!-- Provide the Jira key and link, or explain why this work has no Jira ticket. -->

### Change description

<!--
Describe the change and map each applicable Acceptance Criterion or agreed
outcome to its implementation and verification evidence.
-->

### Testing done

<!--
List exact commands and results, manual scenarios, the environment used, and
checks not run with reasons.
-->

### Human verification and limitations

<!--
For each check requiring a human or unavailable environment, account,
permission, or specialist tool, list:
- the scenario
- the required setup
- the expected result

Disclose known limitations, assumptions, and non-blocking follow-up work.
-->

### Breaking change

<!--
Describe breaking, migration, configuration, compatibility, deployment-order,
rollout, rollback, or operational impact.
-->

### Security Vulnerability Assessment

<!-- Describe the security assessment. List any CVE suppressions, their rationale, and mitigating controls. -->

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
