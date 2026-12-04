package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrisonMessageFixtureTest {
    @Test
    void createsPrisonWireContract() throws Exception {
        var first = PrisonMessageFixture.baseline("P11091-012345abcdef-A");
        var second = PrisonMessageFixture.baseline("P11091-012345abcdef-B");
        var message = PrisonMessageFixture.create(List.of(first, second));
        var json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(message.body()));
        var header = json.get("header");
        assertThat(header.get("message_id").asText()).isEqualTo(message.id().toString());
        assertThat(UUID.fromString(header.get("message_id").asText())).isEqualTo(message.id());
        assertThat(Instant.parse(header.get("created_date_time").asText())).isNotNull();
        assertThat(header.get("message_type").asText()).isEqualTo("ReferenceData");
        assertThat(header.get("data_product").asText()).isEqualTo("Prison");
        assertThat(header.get("operation").asText()).isEqualTo("PUBLISH");
        assertThat(header.get("source_system").asText()).isEqualTo("Semarchy");
        assertThat(header.get("release_package_id").asInt()).isEqualTo(1);
        assertThat(header.get("record_count").asInt()).isEqualTo(2);
        var records = json.get("payload").get("records");
        assertThat(records.size()).isEqualTo(2);
        assertThat(records.get(0).get("name").asText()).isEqualTo(first.name());
        assertThat(records.get(1).get("name").asText()).isEqualTo(second.name());
        for (var record : records) {
            assertThat(record.has("prison_id")).isFalse();
            assertThat(record.get("start_date").asText()).isEqualTo("2026-01-01");
            assertThat(record.get("end_date").isNull()).isTrue();
            assertThat(record.get("publishing_status").asText()).isEqualTo("Active");
            assertThat(record.get("contact_information").isEmpty()).isTrue();
            assertThat(record.get("addresses").size()).isEqualTo(1);
            var address = record.get("addresses").get(0);
            assertThat(address.get("address_type").asText()).isEqualTo("PRIS");
            assertThat(address.get("address_line_1").asText()).isEqualTo("1 Test Road");
            assertThat(address.get("address_line_2").asText()).isEqualTo("Test District");
            assertThat(address.get("address_line_3").asText()).isEqualTo("Test Town");
            assertThat(address.get("address_line_4").asText()).isEqualTo("Test County");
            assertThat(address.get("address_line_5").asText()).isEqualTo("England");
            assertThat(address.get("postcode").asText()).isEqualTo("NE1 2BB");
        }
        assertThat(first.address()).isEqualTo(new PrisonMessageFixture.AddressData(
            "1 Test Road", "Test District", "Test Town", "Test County", "England", "NE1 2BB"));
        assertThat(first.omittedFields()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void regeneratesPublicationIdentity() {
        var record = PrisonMessageFixture.baseline("P11091-012345abcdef-A");
        final var before = Instant.now();
        var first = PrisonMessageFixture.create(List.of(record));
        var firstHeader = (Map<String, Object>) first.body().get("header");
        firstHeader.put("source_system", "Mutated");
        var second = PrisonMessageFixture.create(List.of(record));
        var secondHeader = (Map<?, ?>) second.body().get("header");
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(secondHeader.get("source_system")).isEqualTo("Semarchy");
        var firstTime = Instant.parse((String) firstHeader.get("created_date_time"));
        var secondTime = Instant.parse((String) secondHeader.get("created_date_time"));
        assertThat(firstTime).isBetween(before, Instant.now());
        assertThat(secondTime).isBetween(firstTime, Instant.now());
        var changed = PrisonMessageFixture.withOverrides(record, Map.of("address_line_1", "Updated Road"));
        PrisonMessageFixture.create(List.of(changed));
        assertThat(wireAddress(first).get("address_line_1")).isEqualTo("1 Test Road");
        assertThat(wireAddress(second).get("address_line_1")).isEqualTo("1 Test Road");
    }

    @Test
    void preservesExplicitNullAndOmission() {
        var original = PrisonMessageFixture.baseline("P11091-012345abcdef-A");
        var changed = PrisonMessageFixture.withOverrides(original,
            Map.of("address_line_4", "<null>", "address_line_5", "<omit>"));
        assertThat(changed.address().line4()).isNull();
        assertThat(changed.address().line5()).isNull();
        assertThat(changed.omittedFields()).containsExactly("address_line_5");
        assertThat(original.address().line4()).isEqualTo("Test County");
        assertThat(original.address().line5()).isEqualTo("England");
        assertThat(changed.name()).isEqualTo(original.name());
        var wire = wireAddress(PrisonMessageFixture.create(List.of(changed)));
        assertThat(wire.containsKey("address_line_4")).isTrue();
        assertThat(wire.get("address_line_4")).isNull();
        assertThat(wire.containsKey("address_line_5")).isFalse();
        for (String field : List.of("address_line_1", "address_line_2", "address_line_3", "address_line_4",
            "address_line_5", "postcode")) {
            var omitted = PrisonMessageFixture.withOverrides(original, Map.of(field, "<omit>"));
            assertThat(wireAddress(PrisonMessageFixture.create(List.of(omitted))).containsKey(field)).isFalse();
            var explicitNull = PrisonMessageFixture.withOverrides(omitted, Map.of(field, "<null>"));
            assertThat(explicitNull.omittedFields()).doesNotContain(field);
            var nullWire = wireAddress(PrisonMessageFixture.create(List.of(explicitNull)));
            assertThat(nullWire.containsKey(field)).isTrue();
            assertThat(nullWire.get(field)).isNull();
            var populated = PrisonMessageFixture.withOverrides(omitted, Map.of(field, "Updated"));
            assertThat(populated.omittedFields()).doesNotContain(field);
            assertThat(wireAddress(PrisonMessageFixture.create(List.of(populated))).get(field)).isEqualTo("Updated");
        }
        var omissions = new HashSet<>(Set.of("address_line_5"));
        var copied = new PrisonMessageFixture.RecordData(changed.name(), changed.address(), omissions);
        omissions.clear();
        assertThat(copied.omittedFields()).containsExactly("address_line_5");
        assertThatThrownBy(() -> copied.omittedFields().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(copied.omittedFields()).containsExactly("address_line_5");
    }

    @Test
    void rejectsUnsupportedOverrides() {
        var baseline = PrisonMessageFixture.baseline("P11091-012345abcdef-A");
        for (String field : List.of("name", "prison_id", "address_type", "unknown")) {
            assertThatThrownBy(() -> PrisonMessageFixture.withOverrides(baseline, Map.of(field, "Changed")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Unsupported prison override: " + field);
        }
    }

    @Test
    void emptyAddressTypeLeavesTheOtherBatchRecordValid() throws Exception {
        var first = PrisonMessageFixture.baseline("P11091-012345abcdef-A");
        var second = PrisonMessageFixture.baseline("P11091-012345abcdef-B");
        var invalid = PrisonMessageFixture.withEmptyAddressType(List.of(first, second));
        var json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(invalid.body()));

        assertThat(json.path("header").path("record_count").asInt()).isEqualTo(2);
        var records = json.path("payload").path("records");
        assertThat(records.get(0).path("name").asText()).isEqualTo(first.name());
        assertThat(records.get(0).path("addresses").get(0).path("address_type").asText()).isEqualTo("PRIS");
        assertThat(records.get(1).path("name").asText()).isEqualTo(second.name());
        var invalidType = records.get(1).path("addresses").get(0).path("address_type");
        assertThat(invalidType.isTextual()).isTrue();
        assertThat(invalidType.textValue()).isEmpty();
        var unchanged = new ObjectMapper().valueToTree(PrisonMessageFixture.create(List.of(first, second)).body());
        assertThat(unchanged.path("payload").path("records").get(1).path("addresses").get(0)
            .path("address_type").asText()).isEqualTo("PRIS");
    }

    private static Map<?, ?> wireAddress(PrisonMessageFixture.Message message) {
        var payload = (Map<?, ?>) message.body().get("payload");
        var record = (Map<?, ?>) ((List<?>) payload.get("records")).getFirst();
        return (Map<?, ?>) ((List<?>) record.get("addresses")).getFirst();
    }
}
