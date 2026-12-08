@Opal @R1CReferenceData @JIRA-EPIC:PO-10769
Feature: Prisons Reference Data

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario: Reject an invalid batch without creating either prison
    Given a two-prison publication is loaded from the JSON fixture
    When I publish the Prisons batch with an empty address type in its last record
    Then the Prisons publication is rejected by schema validation
    And neither intended prison has been created
