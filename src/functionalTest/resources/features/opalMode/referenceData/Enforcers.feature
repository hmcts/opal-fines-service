@Opal @JIRA-LABEL:reference-data @R1CReferenceData
Feature: Enforcer Reference Data

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @ExtendedTest @JIRA-STORY:PO-316 @JIRA-EPIC:PO-304 @JIRA-TEST-KEY:PO-5737
  Scenario: Enforcer reference data is available
    When I make a request to enforcer ref data api filtering by name "Alder"
    Then the enforcer ref data matching to result
