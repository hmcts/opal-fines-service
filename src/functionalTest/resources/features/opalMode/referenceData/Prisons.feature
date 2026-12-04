@Opal @R1CReferenceData @JIRA-EPIC:PO-10769
Feature: Prisons Reference Data

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario: Load every record in a controlled Prisons publication batch
    Given a two-prison publication is loaded from the JSON fixture
    When I publish the Prisons request to the reference data topic
    Then the Prisons publication is accepted
    And every published prison has the expected values

  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario: Amend the address of an existing prison using the same name
    Given a prison from the publication fixture has been created and verified
    When I publish these changes for the same prison name
      | field          | value           |
      | address_line_1 | Updated <runId> |
      | address_line_4 | Changed County  |
      | address_line_5 | Changed Region  |
    Then the Prisons publication is accepted
    And every published prison has the expected values
    And the prison keeps its original ID and single name match

  # Developer-confirmed for lines 4 and 5: omission and explicit null both clear existing values.
  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario Outline: Clear optional address lines with <representation> values
    Given a prison from the publication fixture has been created and verified
    When I publish these changes for the same prison name
      | field          | value           |
      | address_line_1 | Cleared <runId> |
      | address_line_2 | <value>         |
      | address_line_3 | <value>         |
      | address_line_4 | <value>         |
      | address_line_5 | <value>         |
    Then the Prisons publication is accepted
    And every published prison has the expected values
    And the prison keeps its original ID and single name match

    Examples:
      | representation | value  |
      | explicit null  | <null> |
      | omitted        | <omit> |

  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario: Republish the same prison names without creating duplicate records
    Given a two-prison publication has been created and verified
    When I republish the same Prisons dataset with updated addresses
    Then the Prisons publication is accepted
    And every published prison has the expected values
    And the prisons keep their original IDs and single name matches

  @PrisonMessageConsumption @JIRA-STORY:PO-11091
  Scenario: Reject an invalid batch without creating either prison
    Given a two-prison publication is loaded from the JSON fixture
    When I publish the Prisons batch with an empty address type in its last record
    Then the Prisons publication is rejected by schema validation
    And neither intended prison has been created
