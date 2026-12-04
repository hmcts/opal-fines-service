package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;
import static uk.gov.hmcts.opal.support.refdata.ProsecutorConsumptionContext.current;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.UUID;
import net.serenitybdd.core.Serenity;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ProsecutorMessageFixture;

/** Steps for publishing a prosecutor fixture and verifying it through the production GET endpoint. */
public class ProsecutorConsumptionStepDef extends BaseStepDef {
    @Given("a new prosecutor request is loaded from the publication JSON fixture")
    public void loadNewProsecutorRequest() {
        current().publication = ProsecutorMessageFixture.fromFixture();
        current().initialName = current().publication.name();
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

    @When("I publish an update with the same prosecutor code and a new name")
    public void updateProsecutorNameAndPost() {
        String updatedName = "Updated Prosecutor " + UUID.randomUUID().toString().substring(0, 8);
        current().publication = current().publication.withName(updatedName);
        current().observed = false;
        postProsecutorRequest();
        if (current().publishResponse.statusCode() != 202) {
            current().observed = true;
        }
    }

    @Then("the created prosecutor is returned with its code and details")
    public void assertPublishedProsecutor() {
        var actual = current().api.await(current().publication.prosecutorCode(), current().processingTimeout(),
            current().pollInterval());
        assertThat(actual.path("prosecutor_code").asText(null)).isEqualTo(current().publication.prosecutorCode());
        assertThat(actual.path("name").asText(null)).isNotBlank();
        assertThat(actual.path("address_line_1").asText(null)).isNotBlank();
        assertThat(actual.path("address_line_2").asText(null)).isNotBlank();
        assertThat(actual.path("postcode").asText(null)).isNotBlank();
        current().observed = true;
    }

    @Then("the prosecutor update is returned by code without duplicates")
    public void assertProsecutorUpdate() {
        String prosecutorCode = current().publication.prosecutorCode();
        String updatedName = current().publication.name();
        var actual = current().api.await(prosecutorCode, updatedName, current().processingTimeout(),
            current().pollInterval());
        assertThat(actual.path("prosecutor_code").asText(null)).isEqualTo(prosecutorCode);
        assertThat(actual.path("name").asText(null)).isEqualTo(updatedName);
        assertThat(actual.path("address_line_1").asText(null)).isNotBlank();
        assertThat(actual.path("address_line_2").asText(null)).isNotBlank();
        assertThat(actual.path("postcode").asText(null)).isNotBlank();
        assertThat(current().api.countByCode(prosecutorCode)).isEqualTo(1);
        current().observed = true;
    }
}
