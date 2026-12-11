package uk.gov.hmcts.opal.steps.refdata;

import static uk.gov.hmcts.opal.support.refdata.ResultConsumptionContext.current;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.ResultApiFixture;
import uk.gov.hmcts.opal.support.refdata.ResultConsumptionContext;

/** Cleans up only the Result record positively identified as scenario-owned. */
@SuppressWarnings("unused") // Cucumber discovers hooks by their annotations.
public class ResultConsumptionHooks extends BaseStepDef {
    @Before(value = "@ResultMessageConsumption", order = 10)
    public void beforeScenario() {
        ResultConsumptionContext.reset();
        current().api = new ResultApiFixture(getTestUrl(), this::authorisedJsonRequest);
    }

    @After(value = "@ResultMessageConsumption", order = 10)
    public void afterScenario(Scenario scenario) {
        try {
            if (current().publication == null || current().api == null) {
                return;
            }
            if (current().publicationMayHaveBeenAccepted && !current().observed) {
                current().api.await(current().publication.resultCode(), current().publication.title(),
                    current().processingTimeout(), current().pollInterval());
                current().observed = true;
            }
            if (current().observed) {
                current().api.deleteOwned(current().publication.resultCode(), current().initialTitle,
                    current().publication.title());
                scenario.log("Deleted scenario-owned Result " + current().publication.resultCode()
                    + " and confirmed it is absent through GET");
            }
        } catch (Exception | AssertionError failure) {
            scenario.log("Result cleanup did not complete; record retained for code "
                + (current().publication == null ? "unknown" : current().publication.resultCode())
                + ": " + failure);
            scenario.attach(failure.toString(), "text/plain", "Result cleanup failure");
            if (!scenario.isFailed()) {
                throw new IllegalStateException("Result cleanup failed", failure);
            }
        } finally {
            ResultConsumptionContext.clear();
        }
    }
}
