@Opal @JIRA-LABEL:account-enquiry @cleanUpData @JIRA-STORY:PO-11194 @JIRA-EPIC:PO-2621
Feature: Activity Notes

  @R1BDrop1
  Scenario: Add a maximum-length activity note to a defendant account
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    And an enforceable defendant account exists with the following details
      | source                       | MAC                                         |
      | business_unit_id             | 77                                          |
      | account_enforcement_court_id | 770000000001                                |
      | account                      | draftAccounts/accountJson/adultAccount.json |
      | account_type                 | Fine                                        |
      | account_status               | Submitted                                   |
      | submitted_by                 | DEFNOTE11194                                |
      | submitted_by_name            | Laura Clerk                                 |
    And a valid activity-note fixture containing exactly 1000 characters
    When I submit the activity-note fixture for the created defendant account
    And I request defendant account history for the created defendant account
    Then the account history contains the submitted activity note with exactly 1000 characters

  @R1BDrop2
  Scenario: Add a maximum-length activity note to a minor-creditor account
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    And a published defendant account exists with an individual minor creditor for search
    When I search for the individual minor creditor created for this scenario
    Then the minor creditor search response contains the created Legacy creditor
    And I remember the created minor creditor account from the search results
    And a valid activity-note fixture containing exactly 1000 characters
    When I submit the activity-note fixture for the created minor-creditor account
    And I request minor creditor account history for the created minor creditor account
    Then the account history contains the submitted activity note with exactly 1000 characters
