@Opal @R1BDrop2 @JIRA-LABEL:account-enquiry @ExcludeFromDemoNightlyAsNotLegacy
Feature: Minor creditor account details

  @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: An unknown minor creditor account returns not found
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    When I request the details of a non-existent minor creditor account
    Then the request is rejected with status 404
    And the minor creditor account details response is an entity not found problem
