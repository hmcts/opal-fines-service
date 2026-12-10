@Legacy @R1BDrop2 @JIRA-LABEL:account-enquiry @MinorCreditorHistory
Feature: Minor Creditor Account History API In Legacy Mode

  @MinorCreditorHistoryHappyPath @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653
  Scenario: Legacy minor creditor account history - E2E.01 Happy path history retrieval
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    # Preprod account 26027848Q, BU 77.
    When I request minor creditor account history for legacy account 20770000012147
    Then the minor creditor account history response is returned as documented
    And the minor creditor account history contains at least the following item counts
      | Financial | 3 |
      | Note      | 1 |
    And the minor creditor account history is ordered newest first

  @MinorCreditorHistoryFiltered @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653
  Scenario: Legacy minor creditor account history - E2E.01a Happy path history retrieval with filters
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    # Preprod account 26027848Q, BU 77; nested history detail regression coverage for PO-11461.
    When I request minor creditor account history for legacy account 20770000012147 with query "dateFrom=2026-12-07&dateTo=2026-12-07&itemTypes=amendment,financial,note"
    Then the minor creditor account history response is returned as documented
    And the minor creditor account history is ordered newest first

  @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653
  Scenario: Legacy minor creditor account history - E2E.02 Authentication propagation returns 401 when authentication is missing or invalid
    When I request minor creditor account history for a non-existent minor creditor account without a token
    Then the minor creditor account history error response matches the standard problem detail contract for status 401
    And the minor creditor account history error response contains no account data
    When I request minor creditor account history for a non-existent minor creditor account with an invalid token
    Then the minor creditor account history error response matches the standard problem detail contract for status 401
    And the minor creditor account history error response contains no account data

  @cleanUpData @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653
  Scenario: Legacy minor creditor account history - E2E.03 Authorization propagation returns 403 when permission is missing
    Given a minor creditor account with representative history exists for submitted by "MCHIST103"
    When the "opal-test-2@dev.platform.hmcts.net" user requests minor creditor account history for the created minor creditor account
    Then the minor creditor account history error response matches the standard problem detail contract for status 403
    And the minor creditor account history error response contains no account data

  @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653 @JIRA-DEFECT:PO-11468
  Scenario: Legacy minor creditor account history - E2E.04 Unknown creditor returns 404
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    When I request minor creditor account history for a non-existent minor creditor account
    Then the minor creditor account history error response matches the standard problem detail contract for status 404
    And the minor creditor account history error response contains no account data

  @MinorCreditorHistoryCombinedFilters @JIRA-STORY:PO-2642 @JIRA-EPIC:PO-2653
  Scenario: E2E.05 Filter contract and date range behaviour
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    # Preprod account 17000187Q, BU 73.
    When I request minor creditor account history for legacy account 20730000000476
    Then the minor creditor account history response is returned as documented
    And the minor creditor account history contains at least the following item counts
      | Financial | 3 |
      | Amendment | 2 |
      | Note      | 1 |
    When I request minor creditor account history for legacy account 20730000000476 with query "dateFrom=2023-03-02&dateTo=2026-12-07&itemTypes=financial,note"
    Then the minor creditor account history response is returned as documented
    And the minor creditor account history response contains only items on or after "2023-03-02"
    And the minor creditor account history response contains only items on or before "2026-12-07"
    And the minor creditor account history contains only the following item types
      | Financial |
      | Note      |
    And the minor creditor account history excludes the following item types
      | Amendment |
    When I request minor creditor account history for legacy account 20730000000476 with query "dateFrom=2022-08-17&dateTo=2023-02-17&itemTypes=financial,note"
    Then the minor creditor account history response is returned as documented
    And the minor creditor account history response contains only items on or after "2022-08-17"
    And the minor creditor account history response contains only items on or before "2023-02-17"
    And the minor creditor account history contains only the following item types
      | Financial |
