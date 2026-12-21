package uk.gov.hmcts.opal.steps.majorcreditor;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import uk.gov.hmcts.opal.steps.BaseStepDef;

import static net.serenitybdd.rest.SerenityRest.then;
import static org.hamcrest.Matchers.equalTo;

/**
 * Defines Cucumber steps for retrieving major creditor at-a-glance details.
 */
public class MajorCreditorAccountAtAGlanceStepDef extends BaseStepDef {

    private static final long UNKNOWN_ACCOUNT_ID = Long.MAX_VALUE;

    /**
     * Requests at-a-glance details for a valid ID outside the test data range.
     */
    @When("I request the major creditor at-a-glance details for a non-existent account")
    public void requestUnknownMajorCreditorAtAGlance() {
        authorisedJsonRequest()
            .when()
            .get(getTestUrl() + "/major-creditor-accounts/{id}/at-a-glance", UNKNOWN_ACCOUNT_ID);
    }

    /**
     * Checks the problem response from the account lookup.
     */
    @Then("the major creditor at-a-glance response is an entity not found problem")
    public void assertMajorCreditorAtAGlanceNotFoundProblem() {
        then()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            .body("status", equalTo(404))
            .body("type", equalTo("https://hmcts.gov.uk/problems/entity-not-found"))
            .body("title", equalTo("Entity Not Found"))
            .body("detail", equalTo("The requested entity could not be found"));
    }
}
