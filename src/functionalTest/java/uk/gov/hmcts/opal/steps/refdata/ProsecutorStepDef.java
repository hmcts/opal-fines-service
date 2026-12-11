package uk.gov.hmcts.opal.steps.refdata;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import uk.gov.hmcts.opal.steps.CommonMethods;

import static net.serenitybdd.rest.SerenityRest.then;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import uk.gov.hmcts.opal.steps.CommonMethods;

/**
 * Functional steps for retrieving an individual prosecutor.
 */
@SuppressWarnings("unused") // Cucumber discovers step definitions by their annotations.
public class ProsecutorStepDef {
    private final CommonMethods methods = new CommonMethods();

    @When("I request prosecutor {string}")
    public void requestProsecutor(String prosecutorId) {
        methods.getRequest("/prosecutors/" + prosecutorId);
    }

    @Then("the prosecutor response has status {int}")
    public void assertProsecutorStatus(int status) {
        then().assertThat().statusCode(status);
    }

    @Then("the prosecutor response contains the expected reference data")
    public void assertProsecutorResponse() {
        then().assertThat()
            .body("prosecutor_code", not(blankOrNullString()))
            .body("name", not(blankOrNullString()))
            .body("address_line_1", not(blankOrNullString()))
            .body("address_line_2", not(blankOrNullString()))
            .body("postcode", not(blankOrNullString()));
    }
}
