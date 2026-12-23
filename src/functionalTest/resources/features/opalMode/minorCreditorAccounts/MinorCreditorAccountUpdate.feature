@Opal @R1BDrop2 @JIRA-LABEL:account-enquiry @ExcludeFromDemoNightlyAsNotLegacy
Feature: Minor creditor account amendments and conversions

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @MinorCreditorUpdatePdpo @JIRA-STORY:PO-10765 @JIRA-EPIC:PO-10729
  Scenario: Updating an individual minor creditor emits an alteration log
    Given an individual minor creditor account exists for amendment
    When I update the created minor creditor account details
    Then the minor creditor update returns its ID and new version ETag, and GET returns the changed details
    And the logging service emits "Update Minor Creditor" with category "Alteration" for the created minor creditor account

  # OpalMinorCreditorIntegrationTest verifies that updating a company queues no PDPO log.
  @MinorCreditorUpdatePdpo @JIRA-STORY:PO-10765 @JIRA-EPIC:PO-10729
  Scenario: Updating a company minor creditor persists the changes and preserves version behaviour
    Given a company minor creditor account exists for amendment
    When I update the created minor creditor account details
    Then the minor creditor update returns its ID and new version ETag, and GET returns the changed details

  @MinorCreditorAmendmentErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Amending an unknown minor creditor account returns 404
    Given an individual minor creditor account exists for amendment
    When I submit a minor creditor amendment for a non-existent account
    Then the request is rejected with status 404
    And the minor creditor amendment returns a problem of type "entity-not-found"

  @MinorCreditorAmendmentErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Amending a minor creditor account with a stale If-Match returns 409
    Given an individual minor creditor account exists for amendment
    And I update the created minor creditor account details
    When I submit a minor creditor amendment with the original If-Match value
    Then the request is rejected with status 409
    And the minor creditor amendment returns a problem of type "optimistic-locking"
    And the rejected minor creditor amendment leaves the account details and version unchanged

  @MinorCreditorAmendmentErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Amending a minor creditor account without If-Match returns 400
    Given an individual minor creditor account exists for amendment
    When I submit a minor creditor amendment without If-Match
    Then the request is rejected with status 400
    And the minor creditor amendment returns a problem of type "missing-header"
    And the minor creditor amendment problem identifies "If-Match" as the missing header
    And the rejected minor creditor amendment leaves the account details and version unchanged

  @MinorCreditorMaximumLength @R1BDrop2 @JIRA-STORY:11192 @JIRA-EPIC:PO-50
  Scenario Outline: Maximum-length <source> to <target> amendment with BACS account number <account_number>
    Given a <source> minor creditor account exists for amendment
    When I amend the minor creditor to a <target> with BACS account number "<account_number>" and maximum-length details
      | group      | field             | value                                              | length |
      | individual | forenames         | Alexandria Catherine                               | 20     |
      | individual | surname           | Montgomery Wellington Hamilton                     | 30     |
      | company    | organisation_name | Maximum Length Minor Creditor Organisation Limited | 50     |
      | address    | address_line_1    | 123 Maximum Length Test Street                     | 30     |
      | address    | address_line_2    | Maximum Length Business Centre                     | 30     |
      | address    | address_line_3    | Test District AB                                   | 16     |
      | address    | address_line_4    | Test County ABCD                                   | 16     |
      | address    | address_line_5    | Test Country ABC                                   | 16     |
      | address    | postcode          | SW1A 1AA                                           | 8      |
      | BACS       | account_name      | Max Account Holder                                 | 18     |
      | BACS       | account_reference | MAX-REFERENCE-1234                                 | 18     |
      | BACS       | sort_code         | 012345                                             | 6      |
    Then the minor creditor amendment succeeds and GET returns the submitted maximum-length details

    Examples: Creditor types, conversions and BACS lengths
      | source     | target     | account_number |
      | individual | individual | none           |
      | individual | individual | 01234567       |
      | company    | company    | none           |
      | company    | company    | 01234567       |
      | individual | company    | 012345         |
      | company    | individual | 0123456        |

    @ExtendedTest
    Examples: Remaining combinations
      | source     | target     | account_number |
      | individual | individual | 012345         |
      | individual | individual | 0123456        |
      | company    | company    | 012345         |
      | company    | company    | 0123456        |
      | individual | company    | none           |
      | individual | company    | 0123456        |
      | individual | company    | 01234567       |
      | company    | individual | none           |
      | company    | individual | 012345         |
      | company    | individual | 01234567       |
