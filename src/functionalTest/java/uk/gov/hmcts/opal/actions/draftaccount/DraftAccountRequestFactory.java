package uk.gov.hmcts.opal.actions.draftaccount;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static uk.gov.hmcts.opal.steps.BaseStepDef.addAllToJsonObject;
import static uk.gov.hmcts.opal.steps.BaseStepDef.addIntToJsonObject;
import static uk.gov.hmcts.opal.steps.BaseStepDef.addLongToJsonObject;
import static uk.gov.hmcts.opal.steps.BaseStepDef.dataExists;
import static uk.gov.hmcts.opal.steps.BaseStepDef.addToJsonObject;
import static uk.gov.hmcts.opal.steps.BaseStepDef.addToJsonObjectOrNull;

/**
 * Builds draft-account request payloads for functional tests from shared JSON fixtures.
 */
public class DraftAccountRequestFactory {

    public static final String DEFAULT_ACCOUNT_PATH = "draftAccounts/accountJson/account.json";

    private static final String MANUAL_ACCOUNT_CREATION_RESOURCE_ROOT =
        "features/opalMode/manualAccountCreation/";

    /**
     * Defines how the `business_unit_id` field should be written into replace payloads.
     */
    public enum BusinessUnitIdMode {
        INTEGER,
        LONG
    }

    /**
     * Builds a create-draft-account request body from the supplied scenario data.
     *
     * @param dataToPost values to include in the request body.
     * @return request body for the create call.
     * @throws JSONException if the JSON payload cannot be created from the supplied values.
     * @throws IOException if a referenced fixture cannot be read.
     */
    public JSONObject buildCreateRequestBody(Map<String, String> dataToPost) throws JSONException, IOException {
        JSONObject postBody = new JSONObject();

        addLongToJsonObject(postBody, dataToPost, "business_unit_id");
        addAllToJsonObject(postBody, dataToPost, "account_type");
        if (dataToPost.containsKey("source")) {
            addToJsonObject(postBody, dataToPost, "source");
        }
        addToJsonObjectOrNull(postBody, dataToPost, "account_status");
        JSONObject accountObject = loadAccountFixture(dataToPost.get("account"));
        applyAccountOverrides(accountObject, dataToPost);
        postBody.put("account", accountObject);
        return postBody;
    }

    /**
     * Builds the standard create-draft-account payload used by negative header/content-type tests.
     *
     * @param businessUnitId business-unit identifier to include in the payload.
     * @return request body for the create call.
     * @throws JSONException if the JSON payload cannot be created from the supplied values.
     * @throws IOException if a referenced fixture cannot be read.
     */
    public JSONObject buildDefaultCreateRequestBody(String businessUnitId)
        throws JSONException, IOException {
        return buildCreateRequestBody(
            Map.of(
                "business_unit_id", businessUnitId,
                "account_type", "Fine",
                "source", "MAC",
                "account_status", "",
                "account", DEFAULT_ACCOUNT_PATH
            )
        );
    }

    /**
     * Builds a replace-draft-account request body from the supplied scenario data.
     *
     * @param dataToPost values to include in the request body.
     * @param businessUnitIdMode numeric mode to use for `business_unit_id`.
     * @return request body for the replace call.
     * @throws JSONException if the JSON payload cannot be created from the supplied values.
     * @throws IOException if a referenced fixture cannot be read.
     */
    public JSONObject buildReplaceRequestBody(Map<String, String> dataToPost, BusinessUnitIdMode businessUnitIdMode)
        throws JSONException, IOException {
        JSONObject postBody = new JSONObject();

        if (businessUnitIdMode == BusinessUnitIdMode.INTEGER) {
            addIntToJsonObject(postBody, dataToPost, "business_unit_id");
        } else {
            addLongToJsonObject(postBody, dataToPost, "business_unit_id");
        }

        addToJsonObject(postBody, dataToPost, "account_type");
        addToJsonObjectOrNull(postBody, dataToPost, "account_status");
        JSONObject accountObject = loadAccountFixture(dataToPost.get("account"));
        applyAccountOverrides(accountObject, dataToPost);
        postBody.put("account", accountObject);
        return postBody;
    }

    /**
     * Loads and normalises the draft-account fixture identified by the supplied relative path.
     *
     * @param relativePath draft-account fixture path relative to the manual-account root.
     * @return parsed and normalised account JSON fixture.
     * @throws IOException if the fixture cannot be read.
     * @throws JSONException if the fixture does not contain valid JSON.
     */
    public JSONObject loadAccountFixture(String relativePath) throws IOException, JSONException {
        String resolvedPath = (relativePath == null || relativePath.isBlank()) ? DEFAULT_ACCOUNT_PATH : relativePath;
        JSONObject accountObject = new JSONObject(readResource(MANUAL_ACCOUNT_CREATION_RESOURCE_ROOT + resolvedPath));

        if (accountObject.has("originator_id")) {
            accountObject.put("originator_id", accountObject.getLong("originator_id"));
        }
        if (accountObject.has("enforcement_court_id")) {
            accountObject.put("enforcement_court_id", accountObject.getLong("enforcement_court_id"));
        }

        if (accountObject.has("offences")) {
            JSONArray offences = accountObject.getJSONArray("offences");
            for (int i = 0; i < offences.length(); i++) {
                JSONObject offence = offences.getJSONObject(i);
                if (offence.has("offence_id")) {
                    offence.put("offence_id", offence.getLong("offence_id"));
                }
            }
        }

        return accountObject;
    }

    /**
     * Applies optional account-level overrides from the scenario data to the loaded fixture.
     *
     * @param accountObject account JSON fixture to mutate.
     * @param dataToPost scenario data containing optional override fields.
     * @throws JSONException if the JSON payload cannot be updated.
     */
    private void applyAccountOverrides(JSONObject accountObject, Map<String, String> dataToPost)
        throws JSONException {
        String accountType = dataToPost.get("account_type");
        if (dataExists(accountType)) {
            accountObject.put("account_type", accountType);
        }

        String originatorType = dataToPost.get("account_originator_type");
        if (dataExists(originatorType)) {
            accountObject.put("originator_type", originatorType);
        }

        String originatorName = dataToPost.get("account_originator_name");
        if (dataExists(originatorName)) {
            accountObject.put("originator_name", originatorName);
        }

        String originatorId = dataToPost.get("account_originator_id");
        if (dataExists(originatorId)) {
            boolean prosecutorCode = ("Fixed Penalty".equals(accountType)
                && ("FP".equals(originatorType) || "TFO".equals(originatorType)))
                || ("Conditional Caution".equals(accountType) && "NEW".equals(originatorType));
            accountObject.put("originator_id", prosecutorCode ? originatorId : Long.parseLong(originatorId));
        }

        String enforcementCourtId = dataToPost.get("account_enforcement_court_id");
        if (dataExists(enforcementCourtId)) {
            long courtId = Long.parseLong(enforcementCourtId);
            accountObject.put("enforcement_court_id", courtId);
            if (accountObject.has("offences")) {
                JSONArray offences = accountObject.getJSONArray("offences");
                for (int i = 0; i < offences.length(); i++) {
                    offences.getJSONObject(i).put("imposing_court_id", courtId);
                }
            }
        }

        applyMinorCreditorOverrides(accountObject, dataToPost);
    }

    /**
     * Applies any supplied functional-test overrides to the first minor creditor in the account.
     *
     * @param accountObject account fixture to update.
     * @param dataToPost optional minor-creditor override values.
     * @throws JSONException if the fixture has invalid JSON or overrides are supplied without a minor creditor.
     */
    private void applyMinorCreditorOverrides(JSONObject accountObject, Map<String, String> dataToPost)
        throws JSONException {
        boolean hasOverrides = dataExists(dataToPost.get("minor_creditor_forenames"))
            || dataExists(dataToPost.get("minor_creditor_surname"))
            || dataExists(dataToPost.get("minor_creditor_address_line_1"))
            || dataExists(dataToPost.get("minor_creditor_post_code"));
        if (!hasOverrides) {
            return;
        }

        JSONArray offences = accountObject.getJSONArray("offences");

        for (int offenceIndex = 0; offenceIndex < offences.length(); offenceIndex++) {
            JSONArray impositions = offences.getJSONObject(offenceIndex).getJSONArray("impositions");

            for (int impositionIndex = 0; impositionIndex < impositions.length(); impositionIndex++) {
                JSONObject imposition = impositions.getJSONObject(impositionIndex);
                if (!imposition.has("minor_creditor") || imposition.isNull("minor_creditor")) {
                    continue;
                }

                JSONObject creditor = imposition.getJSONObject("minor_creditor");
                overrideCreditorField(dataToPost, creditor, "minor_creditor_forenames", "forenames");
                overrideCreditorField(dataToPost, creditor, "minor_creditor_surname", "surname");
                overrideCreditorField(dataToPost, creditor, "minor_creditor_address_line_1", "address_line_1");
                overrideCreditorField(dataToPost, creditor, "minor_creditor_post_code", "post_code");
                return;
            }
        }

        throw new JSONException(
            "Minor-creditor overrides were supplied but the account fixture has no minor creditor"
        );
    }

    /**
     * Copies an optional override value into its minor-creditor JSON field.
     *
     * @param dataToPost source map containing the optional override.
     * @param creditor minor-creditor object to update.
     * @param dataKey key in the source map.
     * @param jsonField field in the minor-creditor JSON object.
     * @throws JSONException if the JSON object cannot be updated.
     */
    private void overrideCreditorField(
        Map<String, String> dataToPost,
        JSONObject creditor,
        String dataKey,
        String jsonField
    ) throws JSONException {
        String value = dataToPost.get(dataKey);
        if (dataExists(value)) {
            creditor.put(jsonField, value);
        }
    }

    /**
     * Reads the supplied classpath resource as a UTF-8 string.
     *
     * @param resourcePath classpath resource path to load.
     * @return resource contents as a string.
     * @throws IOException if the resource cannot be found or read.
     */
    private String readResource(String resourcePath) throws IOException {
        try (InputStream inputStream = DraftAccountRequestFactory.class.getClassLoader()
            .getResourceAsStream(resourcePath)) {
            if (inputStream == null) {
                throw new IOException("Resource not found: " + resourcePath);
            }
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
