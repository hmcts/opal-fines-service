package uk.gov.hmcts.opal.steps;

import static net.serenitybdd.rest.SerenityRest.lastResponse;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.cucumber.java.en.Then;

public class FeatureToggleStepDef {

    /**
     * Asserts that the latest response uses the standard feature-disabled problem detail.
     */
    @Then("the response reports that the feature is disabled")
    public void theResponseReportsThatTheFeatureIsDisabled() {
        lastResponse().then()
            .statusCode(404)
            .body("title", equalTo("Feature Disabled"))
            .body("detail", equalTo("The requested feature is not currently available"))
            .body("type", equalTo("https://hmcts.gov.uk/problems/feature-disabled"))
            .body("retriable", equalTo(false))
            .body("instance", notNullValue())
            .body("operation_id", notNullValue());
    }

    /**
     * Asserts that the latest response was not rejected by the feature-toggle layer.
     */
    @Then("the response does not report that the feature is disabled")
    public void theResponseDoesNotReportThatTheFeatureIsDisabled() {
        assertNotEquals(405, lastResponse().statusCode(), "Response should not be rejected as method not allowed");
        assertFalse(
            lastResponse().asString().contains("https://hmcts.gov.uk/problems/feature-disabled"),
            "Response should not report feature disabled"
        );
    }
}
