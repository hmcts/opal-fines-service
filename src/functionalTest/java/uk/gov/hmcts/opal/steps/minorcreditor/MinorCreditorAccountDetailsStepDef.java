package uk.gov.hmcts.opal.steps.minorcreditor;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import uk.gov.hmcts.opal.steps.BaseStepDef;

import static net.serenitybdd.rest.SerenityRest.then;
import static org.hamcrest.Matchers.equalTo;

/**
 * Defines Cucumber steps for retrieving minor creditor account details.
 */
public class MinorCreditorAccountDetailsStepDef extends BaseStepDef {

    private static final long UNKNOWN_ACCOUNT_ID = Long.MAX_VALUE;

    /**
     * Requests details using a valid account ID outside the test data range.
     */
    @When("I request the details of a non-existent minor creditor account")
    public void requestUnknownMinorCreditorAccountDetails() {
        authorisedJsonRequest()
            .when()
            .get(getTestUrl() + "/minor-creditor-accounts/{id}", UNKNOWN_ACCOUNT_ID);
    }

    /**
     * Checks that the response is the account lookup error rather than a feature-toggle or routing error.
     */
    @Then("the minor creditor account details response is an entity not found problem")
    public void assertMinorCreditorAccountNotFoundProblem() {
        then()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            .body("status", equalTo(404))
            .body("type", equalTo("https://hmcts.gov.uk/problems/entity-not-found"))
            .body("title", equalTo("Entity Not Found"))
            .body("detail", equalTo("The requested entity could not be found"));
    }
}
