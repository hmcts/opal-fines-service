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

  @ProsecutorMessageConsumption @JIRA-STORY:PO-11021 @JIRA-EPIC:PO-9031
  Scenario: Create a prosecutor from the JSON fixture
    Updates to existing Prosecutors Reference Data are correctly processed using Prosecutor Code and saved without creating duplicate records.

    Given a new prosecutor request is loaded from the publication JSON fixture
    When I POST the prosecutor request to the reference data topic
    Then the prosecutor publication response status is 202
    And the created prosecutor is returned with its code and details
    When I publish an update with the same prosecutor code and a new name
    Then the prosecutor publication response status is 202
    And the prosecutor update is returned by code without duplicates
