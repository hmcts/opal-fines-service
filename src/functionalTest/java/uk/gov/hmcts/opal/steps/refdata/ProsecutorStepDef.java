package uk.gov.hmcts.opal.steps.refdata;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import uk.gov.hmcts.opal.steps.CommonMethods;

import static net.serenitybdd.rest.SerenityRest.then;
import static org.hamcrest.Matchers.equalTo;

/**
 * Functional steps for retrieving an individual prosecutor.
 */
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
            .body("name", equalTo("Met Camera Processing Services / Traffic Offence Reports"))
            .body("prosecutor_code", equalTo("001"))
            .body("address_line_1", equalTo("PO Box 510"))
            .body("address_line_2", equalTo("London"))
            .body("postcode", equalTo("DA15 0BQ"));
    }
}
