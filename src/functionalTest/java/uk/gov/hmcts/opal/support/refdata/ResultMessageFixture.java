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
        String title = "Test compensation " + UUID.randomUUID().toString().substring(0, 8);
        ObjectNode message = OBJECT_MAPPER.createObjectNode();
        ObjectNode header = message.putObject("header");
        header.put("message_id", UUID.randomUUID().toString());
        header.put("message_type", "ReferenceData");
        header.put("data_product", "Result");
        header.put("operation", "PUBLISH");
        header.put("source_system", "Semarchy");
        header.put("created_date_time", "2026-01-01T00:00:00Z");
        header.put("release_package_id", 1);
        header.put("record_count", 1);

        ObjectNode result = message.putObject("payload").putArray("records").addObject();
        result.put("result_code", resultCode);
        result.put("result_title", title);
        result.put("result_type", "RESULT");
        result.put("publishing_status", "Active");
        result.put("active", true);
        result.put("imposition", true);
        result.put("imposition_category", "Compensation");
        result.put("imposition_allocation_priority", 1);
        result.put("imposition_creditor", "Any");
        result.put("imposition_accruing", false);
        for (String field : new String[] {
            "enforcement", "enforcement_override", "further_enforcement_warning_required",
            "further_enforcement_disallowed", "enforcement_on_hold", "requires_enforcer",
            "generates_a_hearing", "generates_a_warrant", "collection_order", "disallow_ttp_extension",
            "preserve_last_enforcement_on_ttp_extension", "prevent_payment_card", "lists_monies",
            "allow_payment_terms", "requires_employment_data", "allow_additional_action", "requires_lja",
            "manual_enforcement", "auto_enforcement"
        }) {
            result.put(field, false);
        }
        result.put("next_permitted_actions_type", "ALL");
        result.put("next_permitted_action_count", 0);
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
