package uk.gov.hmcts.opal.actions.defendantaccount;

import io.restassured.response.Response;
import org.json.JSONException;
import org.json.JSONObject;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.opal.steps.BaseStepDef;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DefendantAccountWriteOffActions extends BaseStepDef {

    private static final String ACCOUNTS_PATH = "/defendant-accounts/";
    private static final String ADMIN = "ADMIN";
    private static final String ADMIN_REASON = "JCAM-A";
    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .build();

    public record MajorCreditor(long majorId, String accountId, boolean prosecutionService) {
    }

    public record Imposition(String resultId, String creditorType, String creditorId, Boolean organisation,
                             String minorCreditorName, BigDecimal imposed, BigDecimal paid, BigDecimal balance) {
    }

    public record WriteOffSnapshot(String etag, int businessUnit, String accountStatus,
                                   Map<String, BigDecimal> accountAmounts, Map<String, Imposition> impositions,
                                   List<JsonNode> financialHistory) {
    }

    public List<MajorCreditor> readSelectableMajorCreditors(int businessUnit) {
        Response response = authorisedJsonRequest().queryParam("businessUnit", businessUnit)
            .get(getTestUrl() + "/major-creditors");
        List<MajorCreditor> creditors = new ArrayList<>();
        for (JsonNode row : array(body(response, 200, "Major creditor lookup"), "refData")) {
            if ("MJ".equals(row.path("creditor_account_type").asText())
                && row.path("business_unit_id").asInt() == businessUnit
                && row.path("major_creditor_id").asLong() > 0
                && row.path("creditor_account_id").asLong() > 0
                && row.path("prosecution_service").isBoolean()) {
                creditors.add(new MajorCreditor(row.path("major_creditor_id").asLong(),
                    row.path("creditor_account_id").asText(), row.path("prosecution_service").asBoolean()));
            }
        }
        return creditors;
    }

    public String readAdminReason() {
        Response response = authorisedJsonRequest().queryParam("category", ADMIN)
            .get(getTestUrl() + "/write-off-codes");
        for (JsonNode row : array(body(response, 200, "Admin reason lookup"), "write_off_codes")) {
            if (ADMIN_REASON.equals(row.path("write_off_code_id").asText())) {
                assertTrue(ADMIN.equalsIgnoreCase(row.path("category").asText()), "Expected an Admin reason");
                return ADMIN_REASON;
            }
        }
        throw new AssertionError("Admin reason catalogue is missing the seeded JCAM-A reason");
    }

    public Response postFull(String id, String etag, String reasonCode, String details) throws JSONException {
        JSONObject payload = new JSONObject()
            .put("action_type", "full")
            .put("category", ADMIN)
            .put("write_off_code_id", reasonCode)
            .put("write_off_details", details);
        return authorisedJsonRequest().header("If-Match", etag).body(payload.toString())
            .post(accountUrl(id, "/impositions/write-off"));
    }

    public WriteOffSnapshot readSnapshot(String id) {
        Response response = authorisedJsonRequest().get(accountUrl(id, "/impositions"));
        JsonNode impositions = body(response, 200, "Impositions");
        String etag = response.getHeader("ETag");
        assertTrue(dataExists(etag), "Impositions must expose the current ETag");

        JsonNode header = body(authorisedJsonRequest().get(accountUrl(id, "/header-summary")), 200, "Header Summary");
        JsonNode amounts = header.required("payment_state_summary");
        Map<String, BigDecimal> accountAmounts = Map.of(
            "imposed_amount", money(amounts, "imposed_amount"),
            "paid_amount", money(amounts, "paid_amount"),
            "arrears_amount", money(amounts, "arrears_amount"),
            "account_balance", money(amounts, "account_balance"));

        JsonNode history = body(authorisedJsonRequest().get(accountUrl(id, "/history")), 200, "History");
        List<JsonNode> financial = new ArrayList<>();
        for (JsonNode item : array(history, "historyItems")) {
            if ("Financial".equals(item.path("type").asText())) {
                financial.add(item);
            }
        }

        return new WriteOffSnapshot(etag, header.requiredAt("/business_unit_summary/business_unit_id").asInt(),
            header.requiredAt("/account_status_reference/account_status_code").asText(), accountAmounts,
            impositionMap(impositions), List.copyOf(financial));
    }

    private static JsonNode body(Response response, int expectedStatus, String operation) {
        assertEquals(expectedStatus, response.statusCode(), operation + " HTTP status");
        return JSON.readTree(response.asString());
    }

    private static String accountUrl(String id, String suffix) {
        return getTestUrl() + ACCOUNTS_PATH + id + suffix;
    }

    private static Map<String, Imposition> impositionMap(JsonNode payload) {
        Map<String, Imposition> mapped = new HashMap<>();
        for (JsonNode row : array(payload, "impositions")) {
            JsonNode creditor = row.required("creditor");
            JsonNode flag = creditor.path("minor_creditor_organisation_flag");
            Boolean organisation = flag.isBoolean() ? flag.asBoolean() : null;
            String impositionId = row.required("imposition_id").asText();
            assertTrue(dataExists(impositionId), "Impositions must include a nonblank ID");
            Imposition imposition = new Imposition(row.requiredAt("/imposition/result_id").asText(),
                creditor.requiredAt("/creditor_account_type_reference/creditor_account_type").asText(),
                creditor.required("creditor_account_id").asText(),
                organisation, minorCreditorName(creditor, organisation),
                money(row, "imposed_amount"), money(row, "paid_amount"), money(row, "balance"));
            assertNull(mapped.put(impositionId, imposition), "Duplicate imposition ID " + impositionId);
        }
        return Map.copyOf(mapped);
    }

    private static String minorCreditorName(JsonNode creditor, Boolean organisation) {
        if (organisation == null) {
            return null;
        }
        String path = organisation ? "/company_name/organisation_name" : "/individual_name/surname";
        return creditor.at(path).asText();
    }

    private static JsonNode array(JsonNode parent, String name) {
        JsonNode value = parent.required(name);
        assertTrue(value.isArray(), name + " must be an array");
        return value;
    }

    private static BigDecimal money(JsonNode parent, String name) {
        JsonNode value = parent.required(name);
        assertTrue(value.isNumber(), name + " must be numeric");
        return value.decimalValue().stripTrailingZeros();
    }
}
