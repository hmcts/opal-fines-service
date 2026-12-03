package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;
import static uk.gov.hmcts.opal.support.refdata.ProsecutorConsumptionContext.current;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.serenitybdd.core.Serenity;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ProsecutorMessageFixture;

/** Steps for publishing a prosecutor fixture and verifying it through the production GET endpoint. */
public class ProsecutorConsumptionStepDef extends BaseStepDef {
    @Given("a new prosecutor request is loaded from the publication JSON fixture")
    public void loadNewProsecutorRequest() {
        current().publication = ProsecutorMessageFixture.fromFixture();
        assertThat(current().api.find(current().publication.prosecutorCode()))
            .as("Prosecutor code must be absent before this scenario creates it")
            .isEmpty();
    }

    @When("I POST the prosecutor request to the reference data topic")
    public void postProsecutorRequest() {
        current().publicationMayHaveBeenAccepted = true;
        try {
            current().publishResponse = withoutCredentialLogging(authorisedJsonRequest())
                .body(current().publication.body())
                .post(getTestUrl() + "/testing-support/ref-data/topic");
            if (current().publishResponse.statusCode() != 202) {
                current().publicationMayHaveBeenAccepted = false;
            }
        } catch (RuntimeException exception) {
            // A transport error can happen after Service Bus has accepted the message.
            throw exception;
        }
        Serenity.recordReportData().withTitle("Prosecutor publication request")
            .andContents(current().publication.body());
    }

    @Then("the prosecutor publication response status is {int}")
    public void assertPublicationStatus(int expectedStatus) {
        assertThat(current().publishResponse.statusCode()).isEqualTo(expectedStatus);
    }

    @Then("the prosecutor GET response contains the expected values")
    public void assertPublishedProsecutor() {
        var actual = current().api.await(current().publication.prosecutorCode(), current().publication.name(),
            current().processingTimeout(), current().pollInterval());
        assertThat(actual.path("prosecutor_code").asText()).isEqualTo(current().publication.prosecutorCode());
        assertThat(actual.path("name").asText()).isEqualTo(current().publication.name());
        assertThat(actual.path("address_line_1").asText()).isEqualTo(current().publication.addressLine1());
        assertThat(actual.path("postcode").asText()).isEqualTo(current().publication.postcode());
        current().observed = true;
    }
}
