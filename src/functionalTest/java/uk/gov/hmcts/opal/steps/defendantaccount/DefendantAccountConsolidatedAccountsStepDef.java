package uk.gov.hmcts.opal.steps.defendantaccount;

import io.cucumber.datatable.DataTable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.http.HttpHeaders;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;
import uk.gov.hmcts.opal.workflows.defendantaccount.DefendantAccountEnforcementWorkflow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.serenitybdd.rest.SerenityRest.given;
import static net.serenitybdd.rest.SerenityRest.lastResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Defines Cucumber steps for the defendant-account consolidated-accounts endpoint.
 */
public class DefendantAccountConsolidatedAccountsStepDef extends BaseStepDef {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String CONSOLIDATED_ACCOUNTS_PATH = "/defendant-accounts/%d/consolidated-accounts";
    // Use a BU 77 account ID within the 12-digit range accepted by Legacy.
    private static final long NON_EXISTENT_ACCOUNT_ID = 779_999_999_999L;

    // Cucumber creates a new step-definition instance for each scenario.
    private Map<String, String> expectedConsolidatedChild;

    /**
     * Publishes a fresh account and verifies it is readable through header-summary in the target mode.
     * No consolidation is performed, so the account must have no consolidated children.
     *
     * @throws Exception if mode detection or draft publication fails.
     */
    @Given("a newly published defendant account without consolidated children exists")
    public void newlyPublishedDefendantAccountWithoutConsolidatedChildrenExists() throws Exception {
        Response modeResponse = authorisedJsonRequest()
            .when()
            .get(getTestUrl() + "/testing-support/is-legacy-mode");
        assertEquals(200, modeResponse.statusCode(), "Unexpected legacy-mode status");
        Map<String, String> accountData = new LinkedHashMap<>();
        accountData.put("source", "MAC");
        accountData.put("business_unit_id", "77");
        accountData.put("account", "draftAccounts/accountJson/adultAccount.json");
        accountData.put("account_type", "Fine");
        accountData.put("account_status", "Submitted");
        boolean legacyMode = modeResponse.as(Boolean.class);
        if (legacyMode) {
            // Use the same BU 77 court override as the shared header-summary scenarios.
            accountData.put("account_enforcement_court_id", "770000000001");
        }
        new DefendantAccountEnforcementWorkflow().createEnforceableDefendantAccount(accountData);
        String accountId = scenarioContext().getCreatedDefendantAccountIdOrFail();
        Response headerResponse = authorisedJsonRequest()
            .when()
            .get(getTestUrl() + "/defendant-accounts/" + accountId + "/header-summary");
        assertEquals(200, headerResponse.statusCode(),
            "Published account " + accountId + " is not readable through header-summary; "
                + "consolidated-accounts retrieval has not been attempted");
    }

    /**
     * Verifies the deployed test identity has permission in another BU and none in the account's BU.
     *
     * @param permittedBusinessUnitId business unit granting the required permission.
     * @param accountBusinessUnitId business unit containing the newly created account.
     * @throws Exception if the current user's state cannot be parsed.
     */
    @When("my Search and View Accounts permission is in business unit {int} but not in business unit {int}")
    public void searchAndViewPermissionIsInAnotherBusinessUnit(int permittedBusinessUnitId, int accountBusinessUnitId)
        throws Exception {
        assertTrue(permittedBusinessUnitId != accountBusinessUnitId, "Expected two different business units");
        Response response = authorisedJsonRequest()
            .when()
            .get(getTestUrl() + "/testing-support/user-client/0");
        assertEquals(200, response.statusCode(), "Unable to verify the current user's deployed permissions");
        JsonNode businessUnits = OBJECT_MAPPER.readTree(response.getBody().asString()).path("business_unit_user");
        assertTrue(businessUnits.isArray(), "Expected business_unit_user in the current user's state");
        for (JsonNode businessUnit : businessUnits) {
            assertTrue(businessUnit.path("business_unit_id").isNumber(), "Expected a numeric business unit ID");
            assertTrue(businessUnit.path("permissions").isArray(), "Expected permissions for each business unit");
        }
        assertTrue(hasSearchAndViewPermission(businessUnits, permittedBusinessUnitId),
            "Expected Search and View Accounts permission in the other business unit");
        assertFalse(hasSearchAndViewPermission(businessUnits, accountBusinessUnitId),
            "The cross-BU test user must not have Search and View Accounts permission in the account's BU");
    }

    private boolean hasSearchAndViewPermission(JsonNode businessUnits, int businessUnitId) {
        return businessUnits.valueStream()
            .filter(businessUnit -> businessUnit.path("business_unit_id").asInt() == businessUnitId)
            .flatMap(businessUnit -> businessUnit.path("permissions").valueStream())
            .anyMatch(permission -> permission.path("permission_id").asLong()
                == FinesPermission.SEARCH_AND_VIEW_ACCOUNTS.getId());
    }

    /**
     * Retrieves consolidated accounts using the published account ID held in scenario context.
     */
    @When("I request consolidated accounts for the created defendant account")
    public void requestConsolidatedAccountsForCreatedDefendantAccount() {
        long accountId = Long.parseLong(scenarioContext().getCreatedDefendantAccountIdOrFail());
        getConsolidatedAccounts(BearerTokenStepDef.getToken(), accountId);
    }

    /**
     * Asserts a successful response containing an empty array, rather than a missing account or body.
     *
     * @throws Exception if the response cannot be parsed.
     */
    @Then("the consolidated accounts response is an empty array")
    public void consolidatedAccountsResponseIsAnEmptyArray() throws Exception {
        Response response = lastResponse();
        assertEquals(200, response.statusCode(), "Unexpected consolidated-accounts status");
        JsonNode children = OBJECT_MAPPER.readTree(response.getBody().asString());
        assertTrue(children.isArray(), "Expected a consolidated-accounts array");
        assertEquals(0, children.size(), "A newly published account must have no consolidated children");
    }

    /**
     * Requests consolidated accounts for the supplied defendant account using the current scenario
     * user's bearer token.
     *
     * @param defendantAccountId defendant account identifier to request.
     */
    @When("I request consolidated accounts for defendant account {long}")
    public void requestConsolidatedAccounts(long defendantAccountId) {
        getConsolidatedAccounts(BearerTokenStepDef.getToken(), defendantAccountId);
    }

    /**
     * Finds exactly one known master dataset, independently resolves its child ID, then requests its children.
     *
     * @param businessUnitId business unit containing the master and child accounts.
     * @param datasets independently supplied master/child account numbers and known child fields.
     * @throws JSONException if account-search requests cannot be constructed.
     */
    @When("I request consolidated accounts for a known Legacy master account in business unit {int}")
    public void requestConsolidatedAccountsForKnownLegacyDataset(int businessUnitId, DataTable datasets)
        throws JSONException {
        expectedConsolidatedChild = null;
        List<Map<String, String>> matchingDatasets = new ArrayList<>();
        Map<String, String> masterAccountIds = new LinkedHashMap<>();
        for (Map<String, String> dataset : datasets.asMaps(String.class, String.class)) {
            List<Map<String, Object>> masters = searchAccountsByNumber(
                dataset.get("master_account_number"), businessUnitId);
            assertTrue(masters.size() <= 1, "Expected at most one exact master-account match for "
                + dataset.get("environment"));
            if (!masters.isEmpty()) {
                matchingDatasets.add(dataset);
                masterAccountIds.put(dataset.get("environment"), accountIdFrom(masters.getFirst()));
            }
        }
        assertEquals(1, matchingDatasets.size(),
            "Expected exactly one known Legacy consolidation dataset; matching environments: "
                + masterAccountIds.keySet());
        Map<String, String> selected = matchingDatasets.getFirst();
        List<Map<String, Object>> children = searchAccountsByNumber(selected.get("account_number"), businessUnitId);
        assertEquals(1, children.size(), "Expected the independently supplied child account in the target environment");
        String childId = accountIdFrom(children.getFirst());
        if (dataExists(selected.get("account_id"))) {
            assertEquals(selected.get("account_id"), childId, "Unexpected child ID for " + selected.get("environment"));
        }
        Map<String, String> expectedChild = new LinkedHashMap<>();
        expectedChild.put("account_id", childId);
        expectedChild.put("account_number", selected.get("account_number"));
        expectedConsolidatedChild = Map.copyOf(expectedChild);
        getConsolidatedAccounts(BearerTokenStepDef.getToken(),
            Long.parseLong(masterAccountIds.get(selected.get("environment"))));
    }

    private List<Map<String, Object>> searchAccountsByNumber(String accountNumber, int businessUnitId)
        throws JSONException {
        JSONObject searchRequest = new JSONObject()
            .put("active_accounts_only", false)
            .put("business_unit_ids", new JSONArray().put(businessUnitId))
            .put("reference_number", new JSONObject().put("account_number", accountNumber).put("organisation", false))
            .put("defendant", JSONObject.NULL);
        Response response = authorisedJsonRequest()
            .body(searchRequest.toString())
            .when()
            .post(getTestUrl() + "/defendant-accounts/search");
        assertEquals(200, response.statusCode(), "Unexpected account-search status");
        List<Map<String, Object>> accounts = response.jsonPath().getList("defendant_accounts");
        assertNotNull(accounts, "Expected defendant_accounts in the account-search response");
        return accounts.stream()
            .filter(account -> accountNumber.equals(account.get("account_number")))
            .toList();
    }

    private String accountIdFrom(Map<String, Object> account) {
        Object accountId = account.get("defendant_account_id");
        assertNotNull(accountId, "Expected the defendant account ID in the account-search response");
        return accountId.toString();
    }

    /**
     * Checks the exact set of children and the independently supplied fixture values.
     *
     * @throws Exception if the response cannot be parsed.
     */
    @Then("the consolidated accounts response matches the selected Legacy dataset")
    public void consolidatedAccountsMatchSelectedLegacyDataset() throws Exception {
        assertNotNull(expectedConsolidatedChild, "No Legacy consolidation dataset has been selected");
        Response response = lastResponse();
        assertEquals(200, response.statusCode(), "Unexpected consolidated-accounts status");
        JsonNode children = OBJECT_MAPPER.readTree(response.getBody().asString());
        assertTrue(children.isArray(), "Expected a consolidated-accounts array");
        assertEquals(1, children.size(), "Expected exactly one consolidated child account for the selected dataset");
        JsonNode child = children.get(0);
        assertTrue(child.path("account_id").isNumber(), "Expected a numeric child account ID");
        assertEquals(Long.parseLong(expectedConsolidatedChild.get("account_id")), child.path("account_id").asLong(),
            "Unexpected consolidated child account ID");
        for (Map.Entry<String, String> field : expectedConsolidatedChild.entrySet()) {
            if (!field.getKey().equals("account_id")) {
                assertEquals(field.getValue(), child.path(field.getKey()).asString(),
                    "Unexpected child account field " + field.getKey());
            }
        }
    }

    /**
     * Requests consolidated accounts for an account id outside the functional-test data range.
     */
    @When("I request consolidated accounts for a non-existent defendant account")
    public void requestConsolidatedAccountsForNonExistentDefendantAccount() {
        getConsolidatedAccounts(BearerTokenStepDef.getToken(), NON_EXISTENT_ACCOUNT_ID);
    }

    /**
     * Requests consolidated accounts without an Authorization header.
     *
     * @param defendantAccountId defendant account identifier to request.
     */
    @When("I request consolidated accounts for defendant account {long} without a token")
    public void requestConsolidatedAccountsWithoutToken(long defendantAccountId) {
        getConsolidatedAccounts(null, defendantAccountId);
    }

    /**
     * Requests consolidated accounts with an invalid bearer token.
     *
     * @param defendantAccountId defendant account identifier to request.
     */
    @When("I request consolidated accounts for defendant account {long} with an invalid token")
    public void requestConsolidatedAccountsWithInvalidToken(long defendantAccountId) {
        getConsolidatedAccounts("invalid-token", defendantAccountId);
    }

    /**
     * Asserts the latest error response follows the shared ProblemDetail shape.
     *
     * @param expectedStatus expected HTTP status code.
     * @throws Exception if the response body cannot be parsed as JSON.
     */
    @Then("the consolidated accounts error response matches the standard problem detail contract for status {int}")
    public void consolidatedAccountsErrorResponseMatchesProblemDetailContract(int expectedStatus) throws Exception {
        Response response = lastResponse();
        assertEquals(expectedStatus, response.statusCode(), "Unexpected HTTP status");

        JsonNode root = latestProblemDetail();
        assertTrue(root.isObject(), "Problem detail response should be a JSON object");
        assertTrue(root.path("title").isString(), "title should be a string");
        assertTrue(root.path("detail").isString(), "detail should be a string");
        assertTrue(root.path("status").isInt(), "status should be an integer");
        assertEquals(expectedStatus, root.path("status").asInt(), "Unexpected status in response body");

        validateOptionalTextField(root.path("type"), "type");
        validateOptionalTextField(root.path("instance"), "instance");
        validateOptionalTextField(root.path("operation_id"), "operation_id");
    }

    /**
     * Asserts the latest consolidated-accounts error title contains the expected text.
     *
     * @param expectedText expected title text fragment.
     * @throws Exception if the response body cannot be parsed as JSON.
     */
    @Then("the consolidated accounts error title contains {string}")
    public void consolidatedAccountsErrorTitleContains(String expectedText) throws Exception {
        assertContainsIgnoringCase(latestProblemDetail().path("title").asString(), expectedText, "title");
    }

    /**
     * Asserts the latest consolidated-accounts error detail contains the expected text.
     *
     * @param expectedText expected detail text fragment.
     * @throws Exception if the response body cannot be parsed as JSON.
     */
    @Then("the consolidated accounts error detail contains {string}")
    public void consolidatedAccountsErrorDetailContains(String expectedText) throws Exception {
        assertContainsIgnoringCase(latestProblemDetail().path("detail").asString(), expectedText, "detail");
    }

    /**
     * Asserts the latest consolidated-accounts error response is explicitly non-retriable.
     *
     * @throws Exception if the response body cannot be parsed as JSON.
     */
    @Then("the consolidated accounts error is non-retriable")
    public void consolidatedAccountsErrorIsNonRetriable() throws Exception {
        JsonNode retriable = problemDetailExtensionField("retriable");
        assertTrue(retriable.isBoolean(), "retriable should be a boolean");
        assertFalse(retriable.asBoolean(), "retriable should be false");
    }

    private Response getConsolidatedAccounts(String token, long defendantAccountId) {
        RequestSpecification request = given()
            .accept("*/*")
            .contentType("application/json");

        if (token != null && !token.isBlank()) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }

        return request
            .when()
            .get(getTestUrl() + CONSOLIDATED_ACCOUNTS_PATH.formatted(defendantAccountId));
    }

    private JsonNode latestProblemDetail() throws Exception {
        return OBJECT_MAPPER.readTree(lastResponse().getBody().asString());
    }

    private JsonNode problemDetailExtensionField(String fieldName) throws Exception {
        JsonNode root = latestProblemDetail();
        JsonNode directField = root.path(fieldName);
        return directField.isMissingNode() ? root.path("properties").path(fieldName) : directField;
    }

    private void validateOptionalTextField(JsonNode field, String fieldName) {
        if (!field.isMissingNode() && !field.isNull()) {
            assertTrue(field.isString(), fieldName + " should be a string when present");
        }
    }

    private void assertContainsIgnoringCase(String actual, String expected, String fieldName) {
        assertTrue(
            actual.toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT)),
            fieldName + " should contain '" + expected + "' but was '" + actual + "'");
    }
}
