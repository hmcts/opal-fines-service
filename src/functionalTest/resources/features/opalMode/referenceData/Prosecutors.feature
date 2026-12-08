@Opal @JIRA-LABEL:reference-data @R1CReferenceData @prosecutors
Feature: Prosecutor reference data

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @JIRA-STORY:PO-312 @JIRA-EPIC:PO-304 @ExtendedTest
  Scenario: Prosecutor can be retrieved by prosecutor code
    When I request prosecutor "001"
    Then the prosecutor response has status 200
    And the prosecutor response contains the expected reference data

  @JIRA-STORY:PO-312 @JIRA-EPIC:PO-304 @ExtendedTest
  Scenario: Unknown prosecutor returns not found
    When I request prosecutor "NOT-FOUND"
    Then the prosecutor response has status 404
