package uk.gov.hmcts.opal.workflows.defendantaccount;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.MajorCreditor;
import uk.gov.hmcts.opal.actions.draftaccount.DraftAccountRequestFactory;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

public class DefendantAccountWriteOffFixtureWorkflow {

    private static final Logger LOG = LoggerFactory.getLogger(DefendantAccountWriteOffFixtureWorkflow.class);
    private static final String DRAFT_REVIEWER = "opal-test-11@dev.platform.hmcts.net";
    private static final String FULL_WRITE_OFF_FIXTURE = "draftAccounts/accountJson/fullWriteOffAccount.json";
    private static final String OUTSTANDING_FINE_FIXTURE = "draftAccounts/accountJson/enforcementAccount.json";

    private final DraftAccountRequestFactory draftRequests = new DraftAccountRequestFactory();
    private final DefendantAccountEnforcementWorkflow publication = new DefendantAccountEnforcementWorkflow();
    private final DefendantAccountWriteOffActions writeOff = new DefendantAccountWriteOffActions();

    public record ExpectedImpositions(JSONArray rows, MajorCreditor ordinaryMajor, Optional<MajorCreditor> cpsMajor) {
    }

    public ExpectedImpositions publishAccountWithOutstandingImpositionsAndPaidFine(int businessUnit)
        throws IOException, JSONException {
        JSONObject request = draftRequest(businessUnit, FULL_WRITE_OFF_FIXTURE, "770000000001");
        List<MajorCreditor> creditors = writeOff.readSelectableMajorCreditors(businessUnit);
        MajorCreditor ordinary = creditors.stream().filter(creditor -> !creditor.prosecutionService()).findFirst()
            .orElseThrow(() -> new AssertionError(
                "BU " + businessUnit + " requires a selectable non-CPS major creditor"));
        Optional<MajorCreditor> cps = creditors.stream().filter(MajorCreditor::prosecutionService).findFirst();
        if (cps.isEmpty()) {
            LOG.info("BU {} has no selectable CPS major creditor for the conditional FCOMP row", businessUnit);
        }

        OptionalLong cpsMajorId = cps.isPresent() ? OptionalLong.of(cps.get().majorId()) : OptionalLong.empty();
        JSONObject prepared = FullWriteOffAccountFixture.prepare(
            request, FullWriteOffAccountFixture.nextSuffix(), OptionalLong.of(ordinary.majorId()), cpsMajorId);
        publication.createEnforceableDefendantAccount(prepared, DRAFT_REVIEWER);
        JSONArray expectedRows = prepared.getJSONObject("account").getJSONArray("offences")
            .getJSONObject(0).getJSONArray("impositions");
        return new ExpectedImpositions(expectedRows, ordinary, cps);
    }

    public void publishAccountWithOutstandingFine(int businessUnit) throws IOException, JSONException {
        JSONObject request = draftRequest(businessUnit, OUTSTANDING_FINE_FIXTURE, "730000000043");
        JSONObject prepared = FullWriteOffAccountFixture.prepare(
            request, FullWriteOffAccountFixture.nextSuffix(), OptionalLong.empty(), OptionalLong.empty());
        publication.createEnforceableDefendantAccount(prepared, DRAFT_REVIEWER);
    }

    private JSONObject draftRequest(int businessUnit, String fixture, String courtId)
        throws IOException, JSONException {
        return draftRequests.buildCreateRequestBody(Map.of(
            "business_unit_id", String.valueOf(businessUnit),
            "source", "MAC",
            "account", fixture,
            "account_type", "Fine",
            "account_status", "Submitted",
            "account_enforcement_court_id", courtId));
    }
}
