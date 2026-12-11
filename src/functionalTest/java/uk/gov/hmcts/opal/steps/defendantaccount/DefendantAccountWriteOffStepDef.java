package uk.gov.hmcts.opal.steps.defendantaccount;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.json.JSONException;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.WriteOffSnapshot;
import uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;
import uk.gov.hmcts.opal.workflows.defendantaccount.DefendantAccountWriteOffFixtureWorkflow;
import uk.gov.hmcts.opal.workflows.defendantaccount.DefendantAccountWriteOffFixtureWorkflow.ExpectedImpositions;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class DefendantAccountWriteOffStepDef extends BaseStepDef {

    private static final String TEST_USER_DOMAIN = "@dev.platform.hmcts.net";
    private static final String DETAILS = "Functional full write-off";

    private final DefendantAccountWriteOffFixtureWorkflow fixtures = new DefendantAccountWriteOffFixtureWorkflow();
    private final DefendantAccountWriteOffActions writeOff = new DefendantAccountWriteOffActions();

    private int owningBusinessUnit;
    private ExpectedImpositions expectedImpositions;
    private WriteOffSnapshot before;
    private String reasonCode;
    private Response result;

    @Given("a live fine account in BU {int} has outstanding impositions and a fully paid fine")
    public void createAccountWithOutstandingImpositionsAndPaidFine(int businessUnit)
        throws JSONException, IOException {
        startAccountSetup(businessUnit);
        expectedImpositions = fixtures.publishAccountWithOutstandingImpositionsAndPaidFine(businessUnit);
    }

    @Given("a live fine account in BU {int} has an outstanding fine")
    public void createAccountWithOutstandingFine(int businessUnit) throws JSONException, IOException {
        startAccountSetup(businessUnit);
        fixtures.publishAccountWithOutstandingFine(businessUnit);
    }

    @Given("I record the write-off account state as {string}")
    public void recordStartingState(String user) throws JSONException {
        actAs(user + TEST_USER_DOMAIN);
        before = writeOff.readSnapshot(accountId());
        DefendantAccountWriteOffAssertions.assertStartingAccount(owningBusinessUnit, before);
        if (expectedImpositions != null) {
            DefendantAccountWriteOffAssertions.assertPublishedImpositions(expectedImpositions, before);
        }
    }

    @When("I submit a full administrative write-off for the account")
    public void submitFullWriteOff() throws JSONException {
        reasonCode = writeOff.readAdminReason();
        result = writeOff.postFull(accountId(), before.etag(), reasonCode, DETAILS);
    }

    @Then("the full write-off settles each outstanding imposition exactly once")
    public void assertFullWriteOff() {
        String committedEtag = DefendantAccountWriteOffAssertions.assertWriteOffAccepted(result, before.etag());
        WriteOffSnapshot after = writeOff.readSnapshot(accountId());
        DefendantAccountWriteOffAssertions.assertCommittedWriteOff(before, after, committedEtag, reasonCode, DETAILS);
    }

    @Then("the write-off is forbidden and the financial state is unchanged")
    public void assertWrongBusinessUnitWriteOff() {
        DefendantAccountWriteOffAssertions.assertWriteOffForbidden(result);
        DefendantAccountWriteOffAssertions.assertFinancialStateUnchanged(before, writeOff.readSnapshot(accountId()));
    }

    private void startAccountSetup(int businessUnit) {
        owningBusinessUnit = businessUnit;
        actAs(BearerTokenStepDef.DEFAULT_USER);
    }

    private String accountId() {
        return scenarioContext().getCreatedDefendantAccountIdOrFail();
    }

    private void actAs(String user) {
        String token = BearerTokenStepDef.getAccessTokenForUser(user);
        assertNotNull(token, "The scenario actor must have an access token");
        BearerTokenStepDef.setTokenOverride(token);
        scenarioContext().setCurrentUser(user);
    }
}
