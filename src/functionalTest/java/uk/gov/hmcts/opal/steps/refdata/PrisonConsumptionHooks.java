package uk.gov.hmcts.opal.steps.refdata;

import static uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.current;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import java.util.ArrayList;
import java.util.List;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext;

/** After order 10 precedes generic DataCleanUp (MIN_VALUE), preserving current authentication for cleanup. */
public class PrisonConsumptionHooks extends BaseStepDef {
    @Before(value = "@PrisonMessageConsumption", order = 10)
    public void beforeScenario(Scenario scenario) {
        PrisonConsumptionContext.reset();
        current().settings = PrisonConsumptionContext.Settings.load();
        current().api = new PrisonApiFixture(getTestUrl(), this::authorisedJsonRequest);
        scenario.log("[Prisons] Starting scenario=" + scenario.getName() + ", target=" + getTestUrl()
            + ", runId=" + current().runId);
    }

    @After(value = "@PrisonMessageConsumption", order = 10)
    public void afterScenario(Scenario scenario) {
        List<Throwable> failures = new ArrayList<>();
        try {
            if (current().api == null) {
                return;
            }
            // Never delete while the consumer may still apply the current publication.
            current().observe();
            for (var identity : List.copyOf(current().created.values())) {
                try {
                    current().api.deleteOwned(identity);
                    scenario.log("Owned prison " + identity + ": ID and exact-name absence confirmed");
                } catch (Exception | AssertionError failure) {
                    report(scenario, failure, failures);
                }
            }
        } catch (Exception | AssertionError failure) {
            report(scenario, failure, failures);
        } finally {
            PrisonConsumptionContext.clear();
        }
        if (!failures.isEmpty() && !scenario.isFailed()) {
            IllegalStateException failure = new IllegalStateException("Prison cleanup failed; affected names retained");
            failures.forEach(failure::addSuppressed);
            throw failure;
        }
    }

    private static void report(Scenario scenario, Throwable failure, List<Throwable> failures) {
        failures.add(failure);
        scenario.log("Prison cleanup retained affected names; " + current().evidence());
        scenario.attach(failure + "\n" + current().evidence(), "text/plain", "Prison cleanup failure");
    }
}
