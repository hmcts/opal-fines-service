package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;
import static uk.gov.hmcts.opal.support.refdata.ResultConsumptionContext.current;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.UUID;
import net.serenitybdd.core.Serenity;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ResultMessageFixture;

/** Steps for publishing Result reference data and verifying it through the production API. */
@SuppressWarnings("unused") // Cucumber discovers step definitions by their annotations.
public class ResultConsumptionStepDef extends BaseStepDef {

    @Given("a new result request is prepared for publication")
    public void prepareResultPublication() {
        String resultCode = current().api.allocate();
        current().publication = ResultMessageFixture.create(resultCode);
        current().initialTitle = current().publication.title();
        assertThat(current().api.find(resultCode))
            .as("Result code must be absent before this scenario creates it")
            .isEmpty();
    }

    @When("I POST the result request to the reference data topic")
    public void postResultRequest() {
        current().publicationMayHaveBeenAccepted = true;
        current().publishResponse = withoutCredentialLogging(authorisedJsonRequest())
            .body(current().publication.body())
            .post(getTestUrl() + "/testing-support/ref-data/topic?triggerPull=true");
        if (current().publishResponse.statusCode() == 400) {
            current().publicationMayHaveBeenAccepted = false;
        }
        Serenity.recordReportData().withTitle("Result publication request")
            .andContents(current().publication.body());
    }

    @Then("the result publication response status is {int}")
    public void assertResultPublicationStatus(int expectedStatus) {
        assertThat(current().publishResponse.statusCode())
            .as("Result publication response body: %s", current().publishResponse.asString())
            .isEqualTo(expectedStatus);
    }

    @Then("the created result is returned with its code and details")
    public void assertCreatedResult() {
        var actual = current().api.await(current().publication.resultCode(), current().publication.title(),
            current().processingTimeout(), current().pollInterval());
        assertThat(actual.path("result_id").asText()).isEqualTo(current().publication.resultCode());
        assertThat(actual.path("result_title").asText()).isEqualTo(current().publication.title());
        assertThat(actual.path("result_type").asText()).isEqualTo("Result");
        assertThat(actual.path("imposition_category").asText(null)).isNull();
        current().observed = true;
    }

    @When("I publish an update with the same result code and a new title")
    public void updateResultTitleAndPost() {
        String updatedTitle = "Updated Commission " + UUID.randomUUID().toString().substring(0, 8);
        current().publication = current().publication.withTitle(updatedTitle);
        current().observed = false;
        postResultRequest();
        if (current().publishResponse.statusCode() != 202) {
            current().observed = true;
        }
    }

    @Then("the result update is returned by code without duplicates")
    public void assertResultUpdate() {
        String resultCode = current().publication.resultCode();
        String updatedTitle = current().publication.title();
        var actual = current().api.await(resultCode, updatedTitle, current().processingTimeout(),
            current().pollInterval());
        assertThat(actual.path("result_id").asText()).isEqualTo(resultCode);
        assertThat(actual.path("result_title").asText()).isEqualTo(updatedTitle);
        assertThat(actual.path("imposition_category").asText(null)).isNull();
        assertThat(current().api.countByCode(resultCode)).isEqualTo(1);
        current().observed = true;
    }
}
