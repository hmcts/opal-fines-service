package uk.gov.hmcts.opal.support.refdata;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Builds prison publications while preserving explicit null and omitted address fields. */
public final class PrisonMessageFixture {
    private static final String RESOURCE = "/refdata/prison/publication.json";

    private PrisonMessageFixture() {
    }

    public record AddressData(String line1, String line2, String line3, String line4, String line5, String postcode) {
    }

    public record RecordData(String name, AddressData address, Set<String> omittedFields) {
        public RecordData {
            omittedFields = Set.copyOf(omittedFields);
        }
    }

    public record Message(UUID id, Map<String, Object> body) {
    }

    @SuppressWarnings("unchecked")
    public static RecordData baseline(String name) {
        var template = templateRecord(loadFixture());
        var address = (Map<String, String>) ((List<?>) template.get("addresses")).getFirst();
        return new RecordData(name, addressData(address), Set.of());
    }

    public static RecordData withOverrides(RecordData source, Map<String, String> changes) {
        Map<String, String> fields = addressFields(source.address());
        Set<String> omitted = new HashSet<>(source.omittedFields());
        changes.forEach((field, value) -> {
            if (!fields.containsKey(field)) {
                throw new IllegalArgumentException("Unsupported prison override: " + field);
            }
            fields.put(field, "<null>".equals(value) || "<omit>".equals(value) ? null : value);
            if ("<omit>".equals(value)) {
                omitted.add(field);
            } else {
                omitted.remove(field);
            }
        });
        return new RecordData(source.name(), addressData(fields), omitted);
    }

    @SuppressWarnings("unchecked")
    public static Message create(List<RecordData> records) {
        Map<String, Object> body = loadFixture();
        UUID id = UUID.randomUUID();
        var header = (Map<String, Object>) body.get("header");
        header.put("message_id", id.toString());
        header.put("created_date_time", Instant.now().toString());
        header.put("record_count", records.size());
        var payload = (Map<String, Object>) body.get("payload");
        Map<String, Object> template = templateRecord(body);
        payload.put("records", records.stream().map(record -> wireRecord(record, template)).toList());
        return new Message(id, body);
    }

    /** Keep the preceding record valid so rejection applies to the whole batch. */
    @SuppressWarnings("unchecked")
    public static Message withEmptyAddressType(List<RecordData> records) {
        Message message = create(records);
        var payload = (Map<String, Object>) message.body().get("payload");
        var wireRecords = (List<Map<String, Object>>) payload.get("records");
        var addresses = (List<Map<String, Object>>) wireRecords.getLast().get("addresses");
        addresses.getFirst().put("address_type", "");
        return message;
    }

    private static Map<String, Object> loadFixture() {
        try (var input = PrisonMessageFixture.class.getResourceAsStream(RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing prison publication JSON template");
            }
            return new ObjectMapper().readValue(input, new TypeReference<>() { });
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load prison publication JSON template", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> templateRecord(Map<String, Object> body) {
        var payload = (Map<String, Object>) body.get("payload");
        return (Map<String, Object>) ((List<?>) payload.get("records")).getFirst();
    }

    private static AddressData addressData(Map<String, String> fields) {
        return new AddressData(fields.get("address_line_1"), fields.get("address_line_2"),
            fields.get("address_line_3"), fields.get("address_line_4"), fields.get("address_line_5"),
            fields.get("postcode"));
    }

    private static Map<String, String> addressFields(AddressData address) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("address_line_1", address.line1());
        fields.put("address_line_2", address.line2());
        fields.put("address_line_3", address.line3());
        fields.put("address_line_4", address.line4());
        fields.put("address_line_5", address.line5());
        fields.put("postcode", address.postcode());
        return fields;
    }

    private static Map<String, Object> wireRecord(RecordData record, Map<String, Object> template) {
        Map<String, Object> result = new LinkedHashMap<>(template);
        result.put("name", record.name());
        Map<String, String> address = new LinkedHashMap<>();
        address.put("address_type", "PRIS");
        address.putAll(addressFields(record.address()));
        record.omittedFields().forEach(address::remove);
        result.put("addresses", List.of(address));
        return result;
    }
}
