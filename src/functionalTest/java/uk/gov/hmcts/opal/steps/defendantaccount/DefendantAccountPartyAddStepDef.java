package uk.gov.hmcts.opal.steps.defendantaccount;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import net.serenitybdd.rest.SerenityRest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountEnforcementsActions;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;

/**
 * Functional-test steps for adding defendant-account parties.
 */
public class DefendantAccountPartyAddStepDef extends BaseStepDef {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String BUSINESS_UNIT_ID = "77";
    // Use a BU 77 account ID within the 12-digit range accepted by Legacy.
    private static final String NON_EXISTENT_ACCOUNT_ID = "770000999999";

    private final DefendantAccountEnforcementsActions enforcementActions = new DefendantAccountEnforcementsActions();

    private final Map<String, Integer> expectedLengths = new LinkedHashMap<>();
    private ObjectNode boundaryRequest;
    private String addedPartyId;
    private String associationId;
    private boolean legacyMode;

    /**
     * Adds a non-paying Parent/Guardian to the defendant account created in the scenario.
     */
    @When("^I add a non-paying Parent/Guardian to the created defendant account$")
    public void addNonPayingParentGuardianToCreatedDefendantAccount() {
        postParty(nonPayingParentGuardianRequest());
    }

    /**
     * Sends incomplete JSON with the same headers as a valid add-party request.
     */
    @When("I submit malformed JSON to add a party to the created defendant account")
    public void addPartyWithMalformedJson() {
        postParty("{\"defendant_account_party\":");
    }

    /**
     * Verifies that the API identifies the request body as unreadable.
     */
    @Then("the add-party response identifies an unreadable request body")
    public void assertUnreadableRequestBody() {
        SerenityRest.then()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            .body("status", equalTo(400))
            .body("type", equalTo("https://hmcts.gov.uk/problems/message-not-readable"))
            .body("title", equalTo("Bad Request"))
            .body("detail", equalTo("The request body could not be read. It may be missing or invalid JSON."));
    }

    /**
     * Obtains a valid account ETag before submitting the add request without authentication.
     */
    @When("I submit the add-party request for the created defendant account without an access token")
    public void addPartyWithoutAccessToken() {
        String etag = createdAccountEtag();
        postParty(jsonRequestWithOptionalToken(null), accountUrl(), etag, nonPayingParentGuardianRequest());
    }

    /**
     * Reads the ETag as the fixture owner and submits the write as the specified user.
     *
     * @param user test identity used to attempt the add-party request.
     */
    @When("the {string} user submits the add-party request for the created defendant account")
    public void addPartyAsUser(String user) {
        String etag = createdAccountEtag();
        postParty(jsonRequestWithOptionalToken(BearerTokenStepDef.getAccessTokenForUser(user)), accountUrl(), etag,
            nonPayingParentGuardianRequest());
    }

    /**
     * Sends a valid add-party request to an ID outside the fixture data range.
     */
    @When("I submit a valid add-party request for a non-existent defendant account")
    public void addPartyToUnknownAccount() {
        postParty(authorisedJsonRequest(), getTestUrl() + "/defendant-accounts/" + NON_EXISTENT_ACCOUNT_ID,
            "\"1\"", nonPayingParentGuardianRequest());
    }

    /**
     * Submits a syntactically valid version that differs from the current account version.
     */
    @When("I submit the add-party request for the created defendant account with a non-matching If-Match")
    public void addPartyWithNonMatchingIfMatch() {
        BigInteger currentVersion = new BigInteger(createdAccountEtag().replace("\"", ""));
        String mismatchedEtag = "\"" + currentVersion.add(BigInteger.ONE) + "\"";
        postParty(authorisedJsonRequest(), accountUrl(), mismatchedEtag, nonPayingParentGuardianRequest());
    }

    /**
     * Confirms that the seeded account is consolidated and uses the ETag from that read for the write attempt.
     *
     * @param accountId consolidated account ID from the development seed data.
     */
    @When("I submit a valid add-party request for consolidated defendant account {long}")
    public void addPartyToConsolidatedAccount(long accountId) {
        String targetAccountUrl = getTestUrl() + "/defendant-accounts/" + accountId;
        Response accountStatus = authorisedJsonRequest().get(targetAccountUrl + "/enforcement-status");
        String etag = accountEtag(accountStatus);
        assertEquals("CS", accountStatus.jsonPath().getString("account_status_reference.account_status_code"),
            "Expected the seeded account to be consolidated before attempting to add a party");
        postParty(authorisedJsonRequest(), targetAccountUrl, etag, nonPayingParentGuardianRequest());
    }

    /**
     * Verifies the problem response type and required fields after the HTTP status assertion.
     *
     * @param type final segment of the expected problem type URI.
     */
    @Then("the add-party response is a problem of type {string}")
    public void assertAddPartyProblem(String type) {
        Response response = SerenityRest.lastResponse();
        response.then()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            .body("status", equalTo(response.statusCode()))
            .body("type", equalTo("https://hmcts.gov.uk/problems/" + type))
            .body("title", not(blankOrNullString()))
            .body("detail", not(blankOrNullString()));
    }

    /**
     * Confirms that the account-status check was the reason the request was rejected.
     */
    @Then("the add-party response identifies the consolidated account status as the reason")
    public void assertConsolidatedAccountProblem() {
        SerenityRest.then().body("detail", equalTo(
            "Defendant account update blocked: Account Status Check failed because account_status is CS."));
    }

    private void postParty(String body) {
        String etag = createdAccountEtag();
        postParty(authorisedJsonRequest(), accountUrl(), etag, body);
    }

    private void postParty(RequestSpecification request, String targetAccountUrl, String etag, String body) {
        request
            .header("Business-Unit-Id", BUSINESS_UNIT_ID)
            .header(HttpHeaders.IF_MATCH, etag)
            .body(body)
            .when()
            .post(targetAccountUrl + "/defendant-account-parties");
    }

    private String createdAccountEtag() {
        return accountEtag(enforcementActions.getCreatedDefendantAccountEnforcementStatus());
    }

    private String accountEtag(Response accountResponse) {
        assertEquals(200, accountResponse.statusCode(), "Expected account status request to succeed");
        String etag = accountResponse.getHeader(HttpHeaders.ETAG);
        assertFalse(etag == null || etag.isBlank(), "Expected account status response ETag");
        return etag;
    }

    /**
     * Asserts the add-party response retains its public shape and identifies the new party.
     *
     */
    @Then("^the add-party response identifies a non-paying Parent/Guardian with a party ID$")
    public void addPartyResponseIdentifiesNonPayingParentGuardianWithPartyId() {
        Response response = SerenityRest.lastResponse();
        assertEquals(200, response.statusCode(), "Unexpected add-party status: " + response.getBody().asString());
        assertFalse(response.getHeader(HttpHeaders.ETAG) == null || response.getHeader(HttpHeaders.ETAG).isBlank(),
            "Expected add-party response ETag");

        JsonNode party = OBJECT_MAPPER.readTree(response.getBody().asString()).path("defendant_account_party");
        assertTrue(party.isObject(), "Expected defendant_account_party in the response");
        assertEquals("Parent/Guardian", party.path("defendant_account_party_type").asString());
        assertFalse(party.path("is_debtor").asBoolean(true), "Expected Parent/Guardian not to be a debtor");

        String partyId = party.path("party_details").path("party_id").asString();
        assertTrue(partyId != null && !partyId.isBlank(), "Expected response to contain the added party ID");
        scenarioContext().rememberPartyId("Parent/Guardian", partyId);
    }

    @When("^I add a non-paying Parent/Guardian using the maximum-length visible fixture$")
    public void addMaximumLengthGuardian(DataTable fixture) {
        boundaryRequest = (ObjectNode) OBJECT_MAPPER.readTree(nonPayingParentGuardianRequest());
        ObjectNode party = (ObjectNode) boundaryRequest.path("defendant_account_party");
        expectedLengths.clear();
        for (Map<String, String> row : fixture.asMaps()) {
            String path = row.get("path");
            String value = row.get("value");
            int length = Integer.parseInt(row.get("length"));
            assertEquals(length, value.length(), "Invalid fixture length at " + path);
            if (path.contains("telephone_number")) {
                assertTrue(value.matches("[0-9 ]+"), "Phone fixture must contain only digits and spaces");
                assertEquals(11, value.replace(" ", "").length(), "Phone fixture must contain 11 digits");
            }
            int separator = path.lastIndexOf('/');
            party.withObject(path.substring(0, separator)).put(path.substring(separator + 1), value);
            expectedLengths.put(path, length);
        }
        assertFalse(expectedLengths.isEmpty(), "Expected visible boundary values");
        Response mode = authorisedJsonRequest().get(getTestUrl() + "/testing-support/is-legacy-mode");
        assertEquals(200, mode.statusCode(), "Legacy mode lookup status");
        JsonNode modeValue = OBJECT_MAPPER.readTree(mode.asString());
        assertTrue(modeValue != null && modeValue.isBoolean(), "Expected a boolean Legacy mode response");
        legacyMode = modeValue.asBoolean();
        postParty(boundaryRequest.toString());
    }

    @Then("^the added Parent/Guardian can be identified on the account$")
    public void identifyAddedGuardian() {
        addPartyResponseIdentifiesNonPayingParentGuardianWithPartyId();
        addedPartyId = OBJECT_MAPPER.readTree(SerenityRest.lastResponse().asString())
            .at("/defendant_account_party/party_details/party_id").asString();
        Response header = authorisedJsonRequest().get(accountUrl() + "/header-summary");
        assertEquals(200, header.statusCode(), "Account header GET failed: " + header.asString());
        associationId = header.jsonPath().getString("parent_guardian_party_id");
        assertTrue(associationId != null && !associationId.isBlank(), "Expected a guardian on the account");
    }

    @When("^I retrieve the added Parent/Guardian party details$")
    public void retrieveAddedGuardian() {
        authorisedJsonRequest().get(accountUrl() + "/defendant-account-parties/" + associationId);
    }

    @Then("^the added Parent/Guardian details preserve the visible fixture content and lengths$")
    public void assertGuardianBoundaryValues() {
        Response response = SerenityRest.lastResponse();
        assertEquals(200, response.statusCode(), "Guardian GET failed: " + response.asString());
        JsonNode party = OBJECT_MAPPER.readTree(response.asString()).path("defendant_account_party");
        assertEquals(addedPartyId, party.at("/party_details/party_id").asString(), "Expected the added guardian");
        assertEquals("Parent/Guardian", party.path("defendant_account_party_type").asString());
        assertFalse(party.path("is_debtor").asBoolean(true), "Expected a non-paying guardian");
        assertFalse(party.at("/party_details/organisation_flag").asBoolean(true), "Expected an individual guardian");
        JsonNode submitted = boundaryRequest.path("defendant_account_party");
        if (legacyMode) {
            assertLegacyGuardianNameAndAddress(submitted, party);
        }
        expectedLengths.forEach((path, length) -> {
            // Legacy contact persistence is excluded from this scenario.
            if (legacyMode && (path.equals("/party_details/individual_details/forenames")
                || path.equals("/party_details/individual_details/surname")
                || path.equals("/address/address_line_3") || path.equals("/address/postcode")
                || path.startsWith("/contact_details/"))) {
                return;
            }
            assertTrue(party.at(path).isString(), "Expected persisted text at " + path);
            assertEquals(submitted.at(path).asString(), party.at(path).asString(), "Changed content at " + path);
            assertEquals(length.intValue(), party.at(path).asString().length(), "Changed length at " + path);
        });
    }

    private void assertLegacyGuardianNameAndAddress(JsonNode submitted, JsonNode party) {
        String names = "/party_details/individual_details/";
        String combinedName = submitted.at(names + "forenames").asString() + " "
            + submitted.at(names + "surname").asString();
        int nameLength = expectedLengths.get(names + "forenames") + 1 + expectedLengths.get(names + "surname");
        assertEquals(combinedName, party.at(names + "surname").asString(),
            "Legacy must preserve the full combined guardian name in surname");
        assertEquals(nameLength, party.at(names + "surname").asString().length(),
            "Changed length of the combined guardian name");
        assertTrue(party.at(names + "forenames").isNull() || party.at(names + "forenames").isMissingNode(),
            "Legacy guardian forenames must remain absent");

        String combinedAddress = submitted.at("/address/address_line_3").asString() + " "
            + submitted.at("/address/postcode").asString();
        int addressLength = expectedLengths.get("/address/address_line_3") + 1
            + expectedLengths.get("/address/postcode");
        assertEquals(combinedAddress, party.at("/address/address_line_3").asString(),
            "Legacy must preserve guardian address line 3 and postcode together");
        assertEquals(addressLength, party.at("/address/address_line_3").asString().length(),
            "Changed length of the combined guardian address line");
        assertTrue(party.at("/address/postcode").isNull() || party.at("/address/postcode").isMissingNode(),
            "Legacy guardian postcode must remain in address line 3");
    }

    private String accountUrl() {
        return getTestUrl() + "/defendant-accounts/" + scenarioContext().getCreatedDefendantAccountIdOrFail();
    }

    private String nonPayingParentGuardianRequest() {
        return """
            {
              "defendant_account_party": {
                "defendant_account_party_type": "Parent/Guardian",
                "is_debtor": false,
                "party_details": {
                  "organisation_flag": false,
                  "individual_details": {
                    "title": "Ms",
                    "forenames": "PDPO",
                    "surname": "Functional Guardian",
                    "date_of_birth": null,
                    "age": null,
                    "national_insurance_number": null,
                    "individual_aliases": null
                  }
                },
                "address": {
                  "address_line_1": "1 Test Street",
                  "address_line_2": null,
                  "address_line_3": null,
                  "address_line_4": null,
                  "address_line_5": null,
                  "postcode": "TE1 1ST"
                },
                "contact_details": null,
                "vehicle_details": null,
                "employer_details": null,
                "language_preferences": null
              }
            }
            """;
    }
}
