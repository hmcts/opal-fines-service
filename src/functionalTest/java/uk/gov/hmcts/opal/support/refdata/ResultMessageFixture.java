package uk.gov.hmcts.opal.support.refdata;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.UUID;

/** Builds the Result reference-data message used by the functional publication journey. */
public final class ResultMessageFixture {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ResultMessageFixture() {
    }

    public static Publication create(String resultCode) {
        ObjectNode message = OBJECT_MAPPER.createObjectNode();
        ObjectNode header = message.putObject("header");
        header.put("message_id", UUID.randomUUID().toString());
        header.put("message_type", "ReferenceData");
        header.put("data_product", "Result");
        header.put("operation", "PUBLISH");
        header.put("source_system", "Semarchy");
        header.put("created_date_time", "2026-12-09T13:02:41.154808+00:00");
        header.put("release_package_id", 138);
        header.put("record_count", 1);

        String title = "Test Commission " + UUID.randomUUID().toString().substring(0, 8);
        ObjectNode result = message.putObject("payload").putArray("records").addObject();
        result.put("result_code", resultCode);
        result.put("result_title", title);
        result.putNull("result_title_welsh");
        result.put("result_type", "RESULT");
        result.put("imposition", false);
        result.putNull("imposition_category");
        result.putNull("imposition_allocation_priority");
        result.put("imposition_accruing", false);
        result.putNull("imposition_creditor");
        result.put("enforcement", true);
        result.put("enforcement_override", false);
        result.put("further_enforcement_warning_required", false);
        result.put("further_enforcement_disallowed", false);
        result.put("enforcement_on_hold", false);
        result.put("requires_enforcer", false);
        result.put("generates_a_hearing", false);
        result.put("generates_a_warrant", false);
        result.put("collection_order", false);
        result.put("disallow_ttp_extension", false);
        result.put("preserve_last_enforcement_on_ttp_extension", false);
        result.put("prevent_payment_card", false);
        result.put("lists_monies", false);
        result.put("allow_payment_terms", false);
        result.put("requires_employment_data", false);
        result.put("allow_additional_action", true);
        result.put("next_permitted_actions_type", "ALL");
        result.put("requires_lja", false);
        result.put("manual_enforcement", true);
        result.put("auto_enforcement", false);
        result.put("publishing_status", "Active");
        result.put("active", true);
        ObjectNode parameter = result.putArray("result_parameters").addObject();
        parameter.put("name", "reason");
        parameter.put("prompt", "Reason");
        parameter.put("type", "text-60");
        parameter.put("mandatory", true);
        parameter.put("min", 1);
        parameter.put("max", 24);
        parameter.put("language_dependent", false);
        parameter.putNull("hint");
        parameter.putNull("apidata");
        parameter.putNull("options");
        result.putArray("result_next_permitted_action_mappings");
        return publication(message, resultCode, title);
    }

    private static Publication publication(ObjectNode message, String resultCode, String title) {
        try {
            return new Publication(OBJECT_MAPPER.writeValueAsString(message), resultCode, title);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize Result publication message", exception);
        }
    }

    public record Publication(String body, String resultCode, String title) {

        public Publication withTitle(String updatedTitle) {
            try {
                ObjectNode message = (ObjectNode) OBJECT_MAPPER.readTree(body);
                ((ObjectNode) message.path("header")).put("message_id", UUID.randomUUID().toString());
                ArrayNode records = (ArrayNode) message.path("payload").path("records");
                ((ObjectNode) records.path(0)).put("result_title", updatedTitle);
                return publication(message, resultCode, updatedTitle);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Unable to update Result publication message", exception);
            }
        }
    }
}
