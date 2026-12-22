@Opal @JIRA-LABEL:account-enquiry @R1BDrop1
Feature: Add a defendant account party

  Background:
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user

  @cleanUpData @JIRA-STORY:PO-10745 @JIRA-EPIC:PO-10729
  Scenario: Add a non-paying Parent/Guardian to a defendant account
    Given an auditable defendant account exists for submitted by "PDPOPG001"
    When I add a non-paying Parent/Guardian to the created defendant account
    Then the add-party response identifies a non-paying Parent/Guardian with a party ID

  @cleanUpData @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Adding a defendant account party with malformed JSON returns 400
    Given an auditable defendant account exists for submitted by "DAP400"
    When I submit malformed JSON to add a party to the created defendant account
    Then the request is rejected with status 400
    And the add-party response identifies an unreadable request body

  @cleanUpData @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Adding a defendant account party without an access token returns 401
    Given an auditable defendant account exists for submitted by "DAP401"
    When I submit the add-party request for the created defendant account without an access token
    Then the request is rejected with status 401
    And the add-party response is a problem of type "unauthorized"

  @cleanUpData @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Adding a defendant account party without account maintenance permission returns 403
    Given an auditable defendant account exists for submitted by "DAP403"
    When the "opal-test-2@dev.platform.hmcts.net" user submits the add-party request for the created defendant account
    Then the request is rejected with status 403
    And the add-party response is a problem of type "forbidden"

  @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917 @JIRA-DEFECT:PO-13095
  Scenario: Adding a party to an unknown defendant account returns 404
    When I submit a valid add-party request for a non-existent defendant account
    Then the request is rejected with status 404
    And the add-party response is a problem of type "entity-not-found"

  @cleanUpData @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917 @JIRA-DEFECT:PO-13096
  Scenario: Adding a defendant account party with a non-matching If-Match returns 409
    Given an auditable defendant account exists for submitted by "DAP409"
    When I submit the add-party request for the created defendant account with a non-matching If-Match
    Then the request is rejected with status 409
    And the add-party response is a problem of type "optimistic-locking"

  # Run explicitly against local or Dev. The default staging and demo suites do not load this fixture.
  @Ignore @DefendantPartyAddErrors @JIRA-STORY:PO-11304 @JIRA-EPIC:PO-11917
  Scenario: Adding a party to a consolidated defendant account returns 422
    When I submit a valid add-party request for consolidated defendant account 99000000000015
    Then the request is rejected with status 422
    And the add-party response is a problem of type "unprocessable-entity"
    And the add-party response identifies the consolidated account status as the reason

  # Phone values contain internal spaces: 30 raw characters and 11 digits ignoring spaces.
  @cleanUpData @ExtendedTest @JIRA-STORY:PO-11195 @JIRA-EPIC:PO-10729
  @JIRA-DEFECT:PO-11950
  Scenario: Add a non-paying Parent/Guardian with visible text fields at their limits
    Given an auditable defendant account exists for submitted by "PDPO11195"
    When I add a non-paying Parent/Guardian using the maximum-length visible fixture
      | path                                                         | length | value                                                                        |
      | /party_details/individual_details/forenames                  | 20     | Guardian forenames Z                                                         |
      | /party_details/individual_details/surname                    | 9      | Surname Z                                                                    |
      | /address/address_line_1                                      | 30     | Party address 1 Party addressZ                                               |
      | /address/address_line_2                                      | 20     | Guardian address 2 Z                                                         |
      | /address/address_line_3                                      | 13     | Guardian towZ                                                                |
      | /address/postcode                                            | 8      | AB12 3CD                                                                     |
      | /contact_details/primary_email_address                       | 76     | pppppppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp@example.com |
      | /contact_details/secondary_email_address                     | 76     | ssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssss@example.com |
      | /contact_details/mobile_telephone_number                     | 30     | 0  7  1  2   3  4  5  6 7  8 9                                               |
      | /contact_details/home_telephone_number                       | 30     | 0  2  0  7   9  4  6  0 1  2 3                                               |
      | /contact_details/work_telephone_number                       | 30     | 0  1  6  3   2  9  6  0 1  2 3                                               |
    Then the added Parent/Guardian can be identified on the account
    When I retrieve the added Parent/Guardian party details
    Then the added Parent/Guardian details preserve the visible fixture content and lengths
