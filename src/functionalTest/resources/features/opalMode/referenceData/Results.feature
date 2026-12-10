@Opal @JIRA-LABEL:reference-data @R1CReferenceData @results
Feature: Result reference data

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @JIRA-STORY:PO-11088 @JIRA-EPIC:PO-10769
  Scenario: Result can be retrieved by result code
    When I request result with identifier "FCOMP"
    Then the result response contains
      | result_id           | FCOMP        |
      | result_title        | Compensation |
      | imposition_category | Compensation |
      | result_type         | Result       |

  @JIRA-STORY:PO-11088 @JIRA-EPIC:PO-10769
  Scenario: Unknown result returns not found
    When I request result with identifier "ZZZZZZ"
    Then the request is rejected as not found

  @ResultMessageConsumption @JIRA-STORY:PO-11088 @JIRA-EPIC:PO-10769 @ExtendedTest
  Scenario: Create and update a result without creating duplicates
    Given a new result request is prepared for publication
    When I POST the result request to the reference data topic
    Then the result publication response status is 202
    And the created result is returned with its code and details
    When I publish an update with the same result code and a new title
    Then the result publication response status is 202
    And the result update is returned by code without duplicates
