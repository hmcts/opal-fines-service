package uk.gov.hmcts.opal.support.refdata;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Builds a schema-invalid batch with a valid first record and an invalid final record. */
public final class PrisonMessageFixture {
    private static final String RESOURCE = "/refdata/prison/publication.json";

    private PrisonMessageFixture() {
    }

    public record Message(UUID id, Map<String, Object> body) {
    }

    public static Message invalidBatch(List<String> names) {
        if (names.size() != 2) {
            throw new IllegalArgumentException("Invalid-batch fixture requires exactly two names");
        }
        try (var input = PrisonMessageFixture.class.getResourceAsStream(RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing prison publication JSON template");
            }
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode root = (ObjectNode) mapper.readTree(input);
            UUID id = UUID.randomUUID();
            ObjectNode header = (ObjectNode) root.path("header");
            header.put("message_id", id.toString());
            header.put("created_date_time", Instant.now().toString());
            header.put("record_count", 2);
            var records = root.withArray("/payload/records");
            ObjectNode first = (ObjectNode) records.get(0);
            first.put("name", names.get(0));
            ObjectNode second = first.deepCopy();
            second.put("name", names.get(1));
            ((ObjectNode) second.path("addresses").get(0)).put("address_type", "");
            records.add(second);
            return new Message(id, mapper.convertValue(root, new TypeReference<>() { }));
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load prison publication JSON template", exception);
        }
    }
}
