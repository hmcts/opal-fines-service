@Legacy @DemoOnly @R1BDrop3 @JIRA-LABEL:account-enquiry
Feature: Defendant Account Consolidated Accounts In Legacy Mode

  # Select exactly one known dataset through account-number search in BU 73 (West London).
  # Both datasets assert the same child-account count, ID and account number.
  # Opal happy-path retrieval is covered by ConsolidatedAccountsIntegrationTest with isolated DB fixtures.
  @JIRA-DEFECT:PO-10781 @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332
  Scenario: E2E.01 Happy path consolidated accounts retrieval in Legacy mode
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    When I request consolidated accounts for a known Legacy master account in business unit 73
      | environment | master_account_number | account_number | account_id   |
      | jcde        | 26000512T             | 26000511A      | 730000005594 |
      | preprod     | 26000059M             | 26000060B      | 730000010572 |
    Then the consolidated accounts response matches the selected Legacy dataset
