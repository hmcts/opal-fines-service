package uk.gov.hmcts.opal.steps.refdata;

import static uk.gov.hmcts.opal.support.refdata.ProsecutorConsumptionContext.current;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ProsecutorApiFixture;
import uk.gov.hmcts.opal.support.refdata.ProsecutorConsumptionContext;

/** Cleans up only the prosecutor record positively identified as scenario-owned. */
@SuppressWarnings("unused") // Cucumber discovers hooks by their annotations.
public class ProsecutorConsumptionHooks extends BaseStepDef {
    @Before(value = "@ProsecutorMessageConsumption", order = 10)
    public void beforeScenario() {
        ProsecutorConsumptionContext.reset();
        current().api = new ProsecutorApiFixture(getTestUrl(), this::authorisedJsonRequest);
    }

    @After(value = "@ProsecutorMessageConsumption", order = 10)
    public void afterScenario(Scenario scenario) {
        try {
            if (current().publication == null || current().api == null) {
                return;
            }
            if (current().publicationMayHaveBeenAccepted && !current().observed) {
                current().api.await(current().publication.prosecutorCode(), current().publication.name(),
                    current().processingTimeout(), current().pollInterval());
                current().observed = true;
            }
            if (current().observed) {
                current().api.deleteOwned(current().publication.prosecutorCode(), current().initialName,
                    current().publication.name());
                scenario.log("Deleted scenario-owned prosecutor " + current().publication.prosecutorCode()
                    + " and confirmed it is absent through GET");
            }
        } catch (Exception | AssertionError failure) {
            scenario.log("Prosecutor cleanup did not complete; record retained for code "
                + (current().publication == null ? "unknown" : current().publication.prosecutorCode())
                + ": " + failure);
            scenario.attach(failure.toString(), "text/plain", "Prosecutor cleanup failure");
            if (!scenario.isFailed()) {
                throw new IllegalStateException("Prosecutor cleanup failed", failure);
            }
        } finally {
            ProsecutorConsumptionContext.clear();
        }
    }
}
