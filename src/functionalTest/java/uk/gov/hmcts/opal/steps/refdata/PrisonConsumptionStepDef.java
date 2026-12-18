package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.withoutCredentialLogging;
import static uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.current;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.Message;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

/** Publishes scenario-owned prisons and verifies the current publication through production APIs. */
public class PrisonConsumptionStepDef extends BaseStepDef {
    private static final String SCHEMA_REJECTION = "https://hmcts.gov.uk/problems/json-schema-validation";
    private static final Logger LOGGER = LoggerFactory.getLogger(PrisonConsumptionStepDef.class);

    @Given("a two-prison publication is loaded from the JSON fixture")
    public void loadBatch() {
        assertThat(current().expected).as("Load one fixture per scenario").isEmpty();
        List<RecordData> records = List.of(PrisonMessageFixture.baseline(current().name("A")),
            PrisonMessageFixture.baseline(current().name("B")));
        records.forEach(record -> assertThat(current().api.findByName(record.name()))
            .as("Generated name must be absent before creation: %s", record.name()).isEmpty());
        records.forEach(record -> current().expected.put(record.name(), record));
    }

    @Given("a prison from the publication fixture has been created and verified")
    public void createBaseline() {
        loadSingle();
        publish();
        assertAccepted();
        assertExpectedRows();
    }

    @Given("a two-prison publication has been created and verified")
    public void createBatchBaseline() {
        loadBatch();
        publish();
        assertAccepted();
        assertExpectedRows();
    }

    @When("I republish the same Prisons dataset with updated addresses")
    public void republishBatch() {
        assertThat(current().expected).as("Repeat the controlled two-prison dataset").hasSize(2);
        assertStableIdentities();
        List<RecordData> records = current().expected.values().stream().map(before -> {
            RecordData changed = PrisonMessageFixture.withOverrides(before,
                Map.of("address_line_1", "Republished " + current().runId));
            assertThat(changed.address().line1()).as("Fresh repeat-publication processing marker")
                .isNotEqualTo(before.address().line1());
            return changed;
        }).toList();
        sendPublication(PrisonMessageFixture.create(records), records);
    }

    @When("I publish the Prisons batch with an empty address type in its last record")
    public void publishWithEmptyAddressType() {
        List<RecordData> records = List.copyOf(current().expected.values());
        assertThat(records).as("One valid and one invalid record").hasSize(2);
        sendPublication(PrisonMessageFixture.withEmptyAddressType(records), records);
    }

    @Then("the Prisons publication is rejected by schema validation")
    public void assertRejected() {
        assertThat(current().lastResponse).as("Rejection response; " + current().evidence()).isNotNull();
        assertThat(current().lastResponse.statusCode()).as(current().evidence()).isEqualTo(400);
        assertThat(current().lastResponse.jsonPath().getString("type")).as("Publisher schema rejection")
            .isEqualTo(SCHEMA_REJECTION);
    }

    @Then("neither intended prison has been created")
    public void assertNoPublishedRows() {
        // The publisher validates the entire message before enqueueing any records.
        assertRejected();
        current().expected.keySet().forEach(name -> assertThat(current().api.findByName(name))
            .as("Schema-rejected batch must not create %s", name).isEmpty());
        current().publicationPending = false;
    }

    @When("I publish the Prisons request to the reference data topic")
    public void publish() {
        List<RecordData> records = List.copyOf(current().expected.values());
        sendPublication(PrisonMessageFixture.create(records), records);
    }

    @When("I publish these changes for the same prison name")
    public void publishChanges(DataTable changes) {
        assertThat(current().expected).as("Update one scenario-created prison").hasSize(1);
        RecordData before = current().expected.values().iterator().next();
        assertStableIdentities();
        Map<String, String> overrides = new LinkedHashMap<>();
        changes.asMaps().forEach(row -> overrides.put(row.get("field"), row.get("value")
            .replace("<runId>", current().runId)));
        RecordData changed = PrisonMessageFixture.withOverrides(before, overrides);
        assertThat(changed.address().line1()).as("Each update needs a fresh processing marker")
            .isNotEqualTo(before.address().line1());
        List<RecordData> records = List.of(changed);
        sendPublication(PrisonMessageFixture.create(records), records);
    }

    @Then("the Prisons publication is accepted")
    public void assertAccepted() {
        assertThat(current().lastResponse).as("Publication response; " + current().evidence()).isNotNull();
        assertThat(current().lastResponse.statusCode()).as(current().evidence()).isEqualTo(202);
    }

    @Then("every published prison has the expected values")
    public void assertExpectedRows() {
        assertAccepted();
        current().observe();
        current().expected.forEach((name, record) -> current().api.assertRow(current().created.get(name), record));
    }

    @Then("the prison keeps its original ID and single name match")
    public void assertStableIdentity() {
        assertThat(current().expected).as("One amended prison").hasSize(1);
        assertStableIdentities();
    }

    @Then("the prisons keep their original IDs and single name matches")
    public void assertStableIdentities() {
        assertThat(current().expected).as("Scenario-created prisons").isNotEmpty();
        current().expected.keySet().forEach(name -> {
            assertThat(current().api.findByName(name)).as("Single exact-name match retains the original ID")
                .contains(current().created.get(name));
        });
    }

    private void loadSingle() {
        assertThat(current().expected).as("Load one fixture per scenario").isEmpty();
        RecordData record = PrisonMessageFixture.baseline(current().name("A"));
        assertThat(current().api.findByName(record.name())).as("Generated baseline name must be absent").isEmpty();
        current().expected.put(record.name(), record);
    }

    private void sendPublication(Message message, List<RecordData> records) {
        // Register before POST: asynchronous acceptance may precede a transport failure.
        current().register(message, records);
        long started = System.nanoTime();
        try {
            current().lastResponse = withoutCredentialLogging(authorisedJsonRequest()).body(message.body())
                .post(getTestUrl() + "/testing-support/ref-data/topic?triggerPull=true");
            if (current().lastResponse.statusCode() == 400
                && SCHEMA_REJECTION.equals(current().lastResponse.jsonPath().getString("type"))) {
                // Schema validation precedes publication, so even a later assertion failure needs no processing wait.
                current().publicationPending = false;
            }
            LOGGER.info("[Prisons] Publish response message={} status={} elapsedMs={}", message.id(),
                current().lastResponse.statusCode(), (System.nanoTime() - started) / 1_000_000);
        } catch (Exception | AssertionError failure) {
            LOGGER.warn("[Prisons] Publish failed; {}", current().evidence());
            throw failure;
        }
    }
}
