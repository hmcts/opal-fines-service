package uk.gov.hmcts.opal.steps.defendantaccount;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.math.BigInteger;
import net.serenitybdd.rest.SerenityRest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;

/**
 * Functional-test steps for rejected defendant-account party replacements.
 */
public class DefendantAccountPartyReplaceErrorStepDef extends BaseStepDef {

    private static final String BUSINESS_UNIT_ID = "77";
    private static final String ACCOUNT_PATH = "/defendant-accounts/{accountId}";
    private static final String PARTY_PATH = ACCOUNT_PATH + "/defendant-account-parties/{partyId}";
    // Use a BU 77 account ID within the 12-digit range accepted by Legacy.
    private static final long NON_EXISTENT_ACCOUNT_ID = 770_000_999_999L;
    // Match Legacy's 14-digit defendant account-party IDs, using an unknown account component.
    private static final long NON_EXISTENT_PARTY_ID = 10_770_000_999_999L;
    private static final String VALID_REPLACEMENT = """
        {
          "defendant_account_party_type": "Defendant",
          "is_debtor": true,
          "party_details": {
            "organisation_flag": false,
            "individual_details": {
              "title": "Mr",
              "forenames": "Replacement",
              "surname": "Test Defendant"
            }
          },
          "address": {
            "address_line_1": "1 Test Street",
            "postcode": "TE1 1ST"
          },
          "contact_details": null,
          "vehicle_details": null,
          "employer_details": null,
          "language_preferences": null
        }
        """;

    /**
     * Sends incomplete JSON with valid account and party identifiers and the current ETag.
     */
    @When("I submit malformed JSON to replace the created account's defendant party")
    public void replacePartyWithMalformedJson() {
        ReplacementTarget target = createdDefendantParty();
        putParty(authorisedJsonRequest(), target, "{\"party_details\":");
    }

    /**
     * Reads the fixture as the setup user before submitting the PUT without authentication.
     */
    @When("I submit the replace-party request without an access token")
    public void replacePartyWithoutAccessToken() {
        ReplacementTarget target = createdDefendantParty();
        putParty(jsonRequestWithOptionalToken(null), target, VALID_REPLACEMENT);
    }

    /**
     * Reads the fixture as the setup user before submitting the PUT as the specified user.
     *
     * @param user test identity used to attempt the replacement.
     */
    @When("the {string} user submits the replace-party request")
    public void replacePartyAsUser(String user) {
        ReplacementTarget target = createdDefendantParty();
        putParty(jsonRequestWithOptionalToken(BearerTokenStepDef.getAccessTokenForUser(user)), target,
            VALID_REPLACEMENT);
    }

    /**
     * Changes only the account identifier in an otherwise valid replacement request.
     */
    @When("I submit a valid replace-party request for a non-existent defendant account")
    public void replacePartyForUnknownAccount() {
        ReplacementTarget target = createdDefendantParty();
        Response party = authorisedJsonRequest().get(getTestUrl() + PARTY_PATH, target.accountId(), target.partyId());
        assertEquals(200, party.statusCode(), "Expected the fixture party ID to exist before changing the account ID");
        putParty(authorisedJsonRequest(),
            new ReplacementTarget(NON_EXISTENT_ACCOUNT_ID, target.partyId(), target.etag()), VALID_REPLACEMENT);
    }

    /**
     * Changes only the party identifier, preserving the existing account and its ETag.
     */
    @When("I submit a valid replace-party request for a non-existent party on the created account")
    public void replaceUnknownParty() {
        ReplacementTarget target = createdDefendantParty();
        putParty(authorisedJsonRequest(),
            new ReplacementTarget(target.accountId(), NON_EXISTENT_PARTY_ID, target.etag()), VALID_REPLACEMENT);
    }

    /**
     * Submits a valid version token that differs from the account's current ETag.
     */
    @When("I submit the replace-party request with a non-matching If-Match")
    public void replacePartyWithNonMatchingIfMatch() {
        ReplacementTarget target = createdDefendantParty();
        BigInteger currentVersion = new BigInteger(target.etag().replace("\"", ""));
        String mismatchedEtag = "\"" + currentVersion.add(BigInteger.ONE) + "\"";
        putParty(authorisedJsonRequest(), new ReplacementTarget(target.accountId(), target.partyId(), mismatchedEtag),
            VALID_REPLACEMENT);
    }

    /**
     * Verifies the media type, problem type, and required body fields after the HTTP status assertion.
     *
     * @param type final segment of the expected problem type URI.
     */
    @Then("the replace-party response is a problem of type {string}")
    public void assertReplacePartyProblem(String type) {
        Response response = SerenityRest.lastResponse();
        response.then()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            .body("status", equalTo(response.statusCode()))
            .body("type", equalTo("https://hmcts.gov.uk/problems/" + type))
            .body("title", not(blankOrNullString()))
            .body("detail", not(blankOrNullString()));
    }

    private ReplacementTarget createdDefendantParty() {
        long accountId = Long.parseLong(scenarioContext().getCreatedDefendantAccountIdOrFail());
        Response header = authorisedJsonRequest().get(getTestUrl() + ACCOUNT_PATH + "/header-summary", accountId);
        assertEquals(200, header.statusCode(), "Expected the fixture account header to be available");
        String partyId = header.jsonPath().getString("defendant_account_party_id");
        assertNotNull(partyId, "Expected the defendant's account-party association ID");
        String etag = header.getHeader(HttpHeaders.ETAG);
        assertNotNull(etag, "Expected the fixture account ETag");
        assertFalse(etag.isBlank(), "Expected a non-blank fixture account ETag");
        return new ReplacementTarget(accountId, Long.parseLong(partyId), etag);
    }

    private void putParty(RequestSpecification request, ReplacementTarget target, String body) {
        request.header("Business-Unit-Id", BUSINESS_UNIT_ID)
            .header(HttpHeaders.IF_MATCH, target.etag())
            .body(body)
            .put(getTestUrl() + PARTY_PATH, target.accountId(), target.partyId());
    }

    private record ReplacementTarget(long accountId, long partyId, String etag) {
    }
}
