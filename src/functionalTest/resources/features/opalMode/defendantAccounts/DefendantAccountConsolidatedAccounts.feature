@Opal @JIRA-LABEL:account-enquiry @R1BDrop3
Feature: Defendant Account Consolidated Accounts

  # Creates a fresh account through draft publication in either mode.
  # Existing cleanup removes published Opal accounts; published Legacy account deletion is unsupported.
  @Ignore @JIRA-DEFECT:PO-10781 @cleanUpData @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332
  Scenario: E2E.02 Account without consolidated children returns an empty array
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    And a newly published defendant account without consolidated children exists
    When I request consolidated accounts for the created defendant account
    Then the consolidated accounts response is an empty array

  @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332 @JIRA-TEST-KEY:PO-9535
  Scenario: E2E.03 Non-existent master account returns not found
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    When I request consolidated accounts for a non-existent defendant account
    Then the response status code is 404
    And the consolidated accounts error response matches the standard problem detail contract for status 404
    And the consolidated accounts error title contains "Entity Not Found"
    And the consolidated accounts error detail contains "The requested entity could not be found"
    And the consolidated accounts error is non-retriable

  @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332 @JIRA-TEST-KEY:PO-9536
  Scenario: E2E.04 User without Search and View Accounts permission is forbidden
    Given I am testing as the "opal-test-2@dev.platform.hmcts.net" user
    When I request consolidated accounts for defendant account 999999999
    Then the response status code is 403
    And the consolidated accounts error response matches the standard problem detail contract for status 403
    And the consolidated accounts error title contains "Forbidden"
    And the consolidated accounts error detail contains "Search and View Accounts"
    And the consolidated accounts error is non-retriable

  @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332
  Scenario Outline: E2E.05 Missing or invalid credentials are rejected
    When I request consolidated accounts for defendant account 999999999 <authentication_state>
    Then the response status code is 401
    And the consolidated accounts error response matches the standard problem detail contract for status 401
    And the consolidated accounts error title contains "Unauthorized"
    And the consolidated accounts error is non-retriable

    @JIRA-TEST-KEY:PO-9537
    Examples:
      | authentication_state |
      | without a token      |
    @JIRA-TEST-KEY:PO-9538
    Examples:
      | authentication_state |
      | with an invalid token |

  # opal-test-3 has the seeded Search and View Accounts role in BU 26; the account is created in BU 77.
  # Check deployed permissions so changes to this user's roles cannot weaken the cross-BU assertion.
  # Existing cleanup removes published Opal accounts; published Legacy account deletion is unsupported.
  @Ignore @JIRA-DEFECT:PO-10781 @cleanUpData @JIRA-STORY:PO-2333 @JIRA-EPIC:PO-2332
  Scenario: E2E.06 Permission in another business unit allows retrieval for an account without children
    Given I am testing as the "opal-test@dev.platform.hmcts.net" user
    And a newly published defendant account without consolidated children exists
    When I am testing as the "opal-test-3@dev.platform.hmcts.net" user
    And my Search and View Accounts permission is in business unit 26 but not in business unit 77
    And I request consolidated accounts for the created defendant account
    Then the consolidated accounts response is an empty array
