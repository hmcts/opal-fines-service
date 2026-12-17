package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;
import static uk.gov.hmcts.opal.support.refdata.ProsecutorConsumptionContext.current;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.UUID;
import net.serenitybdd.core.Serenity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ProsecutorMessageFixture;

/** Steps for publishing a prosecutor fixture and verifying it through the production GET endpoint. */
@SuppressWarnings("unused") // Cucumber discovers step definitions by their annotations.
public class ProsecutorConsumptionStepDef extends BaseStepDef {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProsecutorConsumptionStepDef.class);

    @Given("a new prosecutor request is loaded from the publication JSON fixture")
    public void loadNewProsecutorRequest() {
        String prosecutorCode = current().api.allocate();
        LOGGER.info("Allocated prosecutor code {} for reference-data publication test", prosecutorCode);
        current().publication = ProsecutorMessageFixture.fromFixture(prosecutorCode);
        current().initialName = current().publication.name();
        assertThat(current().api.find(current().publication.prosecutorCode()))
            .as("Prosecutor code must be absent before this scenario creates it")
            .isEmpty();
    }

    @When("I POST the prosecutor request to the reference data topic")
    public void postProsecutorRequest() {
        current().publicationMayHaveBeenAccepted = true;
        // Set the flag before POST: a transport failure can occur after Service Bus accepts the message.
        current().publishResponse = withoutCredentialLogging(authorisedJsonRequest())
            .body(current().publication.body())
            .post(getTestUrl() + "/testing-support/ref-data/topic?triggerPull=true");
        // A 400 is a definite rejection; other responses may follow an accepted asynchronous publish.
        if (current().publishResponse.statusCode() == 400) {
            current().publicationMayHaveBeenAccepted = false;
        }
        Serenity.recordReportData().withTitle("Prosecutor publication request")
            .andContents(current().publication.body());
    }

    @Then("the prosecutor publication response status is {int}")
    public void assertPublicationStatus(int expectedStatus) {
        assertThat(current().publishResponse.statusCode())
            .as("Prosecutor publication response body: %s", current().publishResponse.asString())
            .isEqualTo(expectedStatus);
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
