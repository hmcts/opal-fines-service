@Opal @JIRA-LABEL:account-enquiry @R1BDrop2 @ExcludeFromDemoNightlyAsNotLegacy
Feature: Major creditor account at a glance

  @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Major creditor at-a-glance returns 404 for an unknown account
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    When I request the major creditor at-a-glance details for a non-existent account
    Then the request is rejected with status 404
    And the major creditor at-a-glance response is an entity not found problem
