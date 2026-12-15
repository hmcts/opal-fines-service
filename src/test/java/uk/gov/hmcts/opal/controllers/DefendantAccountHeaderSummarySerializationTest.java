package uk.gov.hmcts.opal.controllers;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.config.ObjectMapperConfiguration;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response;

class DefendantAccountHeaderSummarySerializationTest {

    private final ObjectMapper objectMapper = new ObjectMapperConfiguration().jacksonObjectMapper();

    @Test
    void serializesAllowWriteoffsAccordingToPresence() {
        GetDefendantAccountHeaderSummary200Response response = new GetDefendantAccountHeaderSummary200Response();

        assertFalse(serialize(response).has("allow_writeoffs"));

        response.setAllowWriteoffs(true);
        JsonNode allowed = serialize(response).path("allow_writeoffs");
        assertTrue(allowed.isBoolean());
        assertTrue(allowed.booleanValue());

        response.setAllowWriteoffs(false);
        JsonNode disallowed = serialize(response).path("allow_writeoffs");
        assertTrue(disallowed.isBoolean());
        assertFalse(disallowed.booleanValue());

        response.setAllowWriteoffs(null);
        assertFalse(serialize(response).has("allow_writeoffs"));
    }

    private JsonNode serialize(GetDefendantAccountHeaderSummary200Response response) {
        return objectMapper.readTree(objectMapper.writeValueAsString(response));
    }
}
