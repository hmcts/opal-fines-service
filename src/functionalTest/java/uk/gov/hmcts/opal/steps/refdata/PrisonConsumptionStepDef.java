package uk.gov.hmcts.opal.steps.refdata;

import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.LogConfig.logConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;

/** Checks immediate publisher validation without enqueueing or awaiting a valid publication. */
public class PrisonConsumptionStepDef extends BaseStepDef {
    private static final Logger LOGGER = LoggerFactory.getLogger(PrisonConsumptionStepDef.class);
    private List<String> names;
    private PrisonMessageFixture.Message message;
    private Response response;

    @Given("a two-prison publication is loaded from the JSON fixture")
    public void loadBatch() {
        String runId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        names = List.of("P11091-" + runId + "-A", "P11091-" + runId + "-B");
        assertNamesAbsent();
        LOGGER.info("[Prisons] Invalid-batch target={} names={}", getTestUrl(), names);
    }

    @When("I publish the Prisons batch with an empty address type in its last record")
    public void publishWithEmptyAddressType() {
        message = PrisonMessageFixture.invalidBatch(names);
        final long started = System.nanoTime();
        response = request().body(message.body()).post(getTestUrl() + "/testing-support/ref-data/topic");
        LOGGER.info("[Prisons] Invalid-batch message={} status={} elapsedMs={} names={}",
            message.id(), response.statusCode(), (System.nanoTime() - started) / 1_000_000, names);
    }

    @Then("the Prisons publication is rejected by schema validation")
    public void assertRejected() {
        assertThat(response).as("Invalid-batch response").isNotNull();
        assertThat(response.statusCode()).as("Publisher rejection for message %s", message.id()).isEqualTo(400);
        assertThat(response.jsonPath().getString("type")).as("Publisher schema rejection")
            .isEqualTo("https://hmcts.gov.uk/problems/json-schema-validation");
    }

    @Then("neither intended prison has been created")
    public void assertNoPublishedRows() {
        assertRejected();
        assertNamesAbsent();
        LOGGER.info("[Prisons] Rejected message={} names={} absence confirmed", message.id(), names);
    }

    private void assertNamesAbsent() {
        Response listed = request().get(getTestUrl() + "/prisons");
        assertThat(listed.statusCode()).as("Prison list status").isEqualTo(200);
        List<String> existing = listed.jsonPath().getList("prisons.name", String.class);
        assertThat(existing).as("Prison list names").isNotNull();
        assertThat(listed.jsonPath().getInt("count")).as("Count matches list size").isEqualTo(existing.size());
        assertThat(existing).as("Schema-rejected batch names must be absent").doesNotContainAnyElementsOf(names);
    }

    private RequestSpecification request() {
        Duration timeout = Duration.ofSeconds(10);
        return authorisedJsonRequest().config(config().logConfig(logConfig().blacklistHeader("Authorization"))
            .httpClient(httpClientConfig().connectTimeout(timeout).readTimeout(timeout)
                .connectionRequestTimeout(timeout)));
    }
}
