@Opal @JIRA-STORY:PO-12518 @JIRA-EPIC:PO-12491
Feature: Full administrative write-off

  Scenario: Post a full administrative write-off across outstanding impositions
    Given a live fine account in BU 77 has outstanding impositions and a fully paid fine
    And I record the write-off account state as "opal-test"
    When I submit a full administrative write-off for the account
    Then the full write-off settles each outstanding imposition exactly once

  Scenario: Reject a full write-off without the owning-unit grant
    Given a live fine account in BU 73 has an outstanding fine
    And I record the write-off account state as "opal-test-10"
    When I submit a full administrative write-off for the account
    Then the write-off is forbidden and the financial state is unchanged
