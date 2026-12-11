package uk.gov.hmcts.opal.support.refdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** Loads the prosecutor publication example and gives each test run a unique message ID. */
public final class ProsecutorMessageFixture {
    private static final String FIXTURE_PATH = "/refdata/prosecutor/publication.json";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ProsecutorMessageFixture() {
    }

    public static Publication fromFixture(String prosecutorCode) {
        try (InputStream input = ProsecutorMessageFixture.class.getResourceAsStream(FIXTURE_PATH)) {
            if (input == null) {
                throw new IllegalStateException("Missing prosecutor publication fixture: " + FIXTURE_PATH);
            }
            JsonNode root = OBJECT_MAPPER.readTree(input);
            String messageId = UUID.randomUUID().toString();
            ((ObjectNode) root.path("header")).put("message_id", messageId);
            ObjectNode record = (ObjectNode) root.path("payload").path("records").path(0);
            record.put("prosecutor_code", prosecutorCode);
            String name = "Test Prosecutor " + messageId.substring(0, 8);
            record.put("name", name);
            return new Publication(OBJECT_MAPPER.writeValueAsString(root),
                record.path("prosecutor_code").asText(),
                name);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load prosecutor publication fixture", exception);
        }
    }

    public record Publication(String body, String prosecutorCode, String name) {

        public Publication withName(String updatedName) {
            try {
                JsonNode root = OBJECT_MAPPER.readTree(body);
                ((ObjectNode) root.path("header")).put("message_id", UUID.randomUUID().toString());
                ObjectNode record = (ObjectNode) root.path("payload").path("records").path(0);
                record.put("name", updatedName);
                return new Publication(OBJECT_MAPPER.writeValueAsString(root), prosecutorCode, updatedName);
            } catch (IOException exception) {
                throw new IllegalStateException("Unable to update prosecutor publication fixture", exception);
            }
        }
    }
}
