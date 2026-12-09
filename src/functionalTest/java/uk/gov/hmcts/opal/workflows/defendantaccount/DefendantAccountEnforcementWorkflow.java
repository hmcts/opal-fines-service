package uk.gov.hmcts.opal.workflows.defendantaccount;

import io.restassured.response.Response;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountEnforcementsActions;
import uk.gov.hmcts.opal.actions.draftaccount.DraftAccountActions;
import uk.gov.hmcts.opal.actions.draftaccount.DraftAccountRequestFactory;
import uk.gov.hmcts.opal.assertions.CommonResponseAssertions;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;

/**
 * Coordinates the cross-API workflow needed to publish a draft account into a defendant account
 * and then apply and verify an enforcement override.
 */
public class DefendantAccountEnforcementWorkflow extends BaseStepDef {
    private static final String REVIEWING_USER = "opal-test-10@dev.platform.hmcts.net";

    private final DraftAccountRequestFactory draftAccountRequestFactory = new DraftAccountRequestFactory();
    private final DraftAccountActions draftAccountActions = new DraftAccountActions();
    private final DefendantAccountEnforcementsActions enforcementActions = new DefendantAccountEnforcementsActions();
    private final CommonResponseAssertions responseAssertions = new CommonResponseAssertions();

    /**
     * Creates a draft account, publishes it as a defendant account through the reviewing-user
     * path, and remembers the resulting defendant-account ID for later enforcement steps.
     *
     * @param draftAccountData field values used to create the draft account before publication.
     * @throws JSONException if the draft-account publication payload cannot be created.
     * @throws IOException if a supporting draft-account fixture cannot be loaded.
     */
    public void createEnforceableDefendantAccount(Map<String, String> draftAccountData)
        throws JSONException, IOException {
        createEnforceableDefendantAccount(draftAccountRequestFactory.buildCreateRequestBody(draftAccountData),
            REVIEWING_USER);
    }

    /**
     * Publishes a prepared draft request using a reviewer authorised for its business unit.
     *
     * @param draftRequest prepared draft-account request.
     * @param reviewingUser actor who can approve the draft.
     * @throws JSONException if the business unit or publish payload cannot be read.
     */
    public void createEnforceableDefendantAccount(JSONObject draftRequest, String reviewingUser) throws JSONException {
        String businessUnitId = draftRequest.getString("business_unit_id");
        String originalUser = scenarioContext().getCurrentUserOrDefault(BearerTokenStepDef.DEFAULT_USER);

        Response createResponse = draftAccountActions.createDraftAccount(draftRequest);
        responseAssertions.assertStatus(createResponse, 201);
        draftAccountActions.storeCreatedDraftAccountId(createResponse);

        actAs(reviewingUser);
        try {
            Response publishResponse = draftAccountActions.patchCreatedDraftAccount(
                buildPublishPatchData(businessUnitId)
            );
            responseAssertions.assertStatus(publishResponse, 200);
            enforcementActions.storeCreatedDefendantAccountId(publishResponse);
            scenarioContext().removeDraftAccountId(scenarioContext().getLastDraftAccountIdOrFail());
        } finally {
            actAs(originalUser);
        }
    }

    /**
     * Applies an enforcement override to the defendant account created earlier in the scenario.
     * The workflow first retrieves the current enforcement status so it can reuse the returned
     * ETag when issuing the patch request.
     *
     * @param overrideData field values used to build the enforcement-override payload.
     * @throws JSONException if the enforcement-override payload cannot be created.
     */
    public void applyEnforcementOverride(Map<String, String> overrideData) throws JSONException {
        Response getResponse = enforcementActions.getCreatedDefendantAccountEnforcementStatus();
        responseAssertions.assertStatus(getResponse, 200);

        Response patchResponse = enforcementActions.patchCreatedDefendantAccountEnforcementOverride(overrideData);
        responseAssertions.assertStatus(patchResponse, 200);
    }

    /**
     * Adds an enforcement action after retrieving the current account version for the request.
     *
     * @param enforcementData field values used to build the enforcement request.
     * @throws JSONException if the enforcement payload cannot be created.
     */
    public void addEnforcement(Map<String, String> enforcementData) throws JSONException {
        Response getResponse = enforcementActions.getCreatedDefendantAccountEnforcementStatus();
        responseAssertions.assertStatus(getResponse, 200);

        Response postResponse = enforcementActions.addEnforcementToCreatedDefendantAccount(enforcementData);
        responseAssertions.assertStatus(postResponse, 200);
    }

    /**
     * Retrieves the latest defendant-account enforcement status and asserts that it contains the
     * expected override values.
     *
     * @param expectedData field names and values expected in the enforcement-status response.
     */
    public void assertEnforcementStatusContains(Map<String, String> expectedData) {
        Response response = enforcementActions.getCreatedDefendantAccountEnforcementStatus();
        responseAssertions.assertStatus(response, 200);
        responseAssertions.assertResponseContains(response, expectedData);
    }

    /**
     * Builds the draft-account patch payload needed to publish the created draft account into a
     * defendant account that can be used by the enforcement API.
     *
     * @param businessUnitId owning business unit of the draft.
     * @return patch payload for the publication step.
     */
    private Map<String, String> buildPublishPatchData(String businessUnitId) {
        Map<String, String> patchData = new LinkedHashMap<>();
        patchData.put("business_unit_id", businessUnitId);
        patchData.put("account_status", "Publishing Pending");
        patchData.put("If-Match", "0");
        return patchData;
    }

    /**
     * Switches the current scenario to act as the supplied user.
     *
     * @param user user alias or email to use for subsequent API calls.
     */
    private void actAs(String user) {
        BearerTokenStepDef.setTokenOverride(BearerTokenStepDef.getAccessTokenForUser(user));
        scenarioContext().setCurrentUser(user);
    }
}
