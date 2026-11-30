### Jira link

<!-- Provide the Jira key and link, or explain why this work has no Jira ticket. -->

### Change description

<!--
Describe the change and map each applicable Acceptance Criterion to its
implementation and verification evidence.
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

- [ ] Acceptance Criteria are addressed and mapped to evidence.
- [ ] Commits follow the contribution convention.
- [ ] Documentation is updated where needed.
- [ ] Tests cover the affected behaviour where needed.
- [ ] Applicable database changes identify new, updated, or sufficient unchanged
  database-owned SQL coverage, or a justified DB-04 no-assertion decision. Record
  fresh and upgrade evidence and any unresolved tooling prerequisite. Include
  `dbUnitTest` evidence when the Fines pgTAP runner applies.
- [ ] Testing evidence is complete, including relevant checks not run.
- [ ] Human-only verification, limitations, assumptions, and follow-up work are disclosed.
- [ ] Agent review is complete, blocking findings are resolved, and affected checks were repeated.
- [ ] A security assessment is included.
- [ ] Breaking changes are described.
- [ ] Flyway, configuration, deployment, or operational impact is described.
- [ ] Sensitive-data handling has been reviewed.
