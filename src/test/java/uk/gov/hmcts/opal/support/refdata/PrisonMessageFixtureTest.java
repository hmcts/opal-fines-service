package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PrisonMessageFixtureTest {
    @Test
    void invalidBatchPreservesTheValidFirstRecordAndContract() {
        var names = List.of("P11091-012345abcdef-A", "P11091-012345abcdef-B");
        var message = PrisonMessageFixture.invalidBatch(names);
        var json = new ObjectMapper().valueToTree(message.body());
        var header = json.path("header");
        assertThat(header.path("message_id").asText()).isEqualTo(message.id().toString());
        assertThat(Instant.parse(header.path("created_date_time").asText())).isNotNull();
        assertThat(header.path("record_count").asInt()).isEqualTo(2);
        assertThat(header.path("data_product").asText()).isEqualTo("Prison");
        assertThat(header.path("message_type").asText()).isEqualTo("ReferenceData");
        assertThat(header.path("operation").asText()).isEqualTo("PUBLISH");
        var records = json.path("payload").path("records");
        assertThat(records.size()).isEqualTo(2);
        assertThat(records.get(0).path("name").asText()).isEqualTo(names.get(0));
        assertThat(records.get(1).path("name").asText()).isEqualTo(names.get(1));
        assertThat(records.get(0).path("addresses").get(0).path("address_type").asText()).isEqualTo("PRIS");
        var invalidType = records.get(1).path("addresses").get(0).path("address_type");
        assertThat(invalidType.isTextual()).isTrue();
        assertThat(invalidType.textValue()).isEmpty();
        assertThat(records.get(1).path("addresses").get(0)
            .path("address_line_1").asText()).isEqualTo("1 Test Road");
    }

    @Test
    void generatesFreshMessagesWithoutMutatingTheFixture() {
        var names = List.of("P11091-012345abcdef-A", "P11091-012345abcdef-B");
        var first = PrisonMessageFixture.invalidBatch(names);
        first.body().clear();
        var second = PrisonMessageFixture.invalidBatch(names);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.body()).containsKeys("header", "payload");
    }

    @Test
    void rejectsTheWrongNumberOfNames() {
        assertThatThrownBy(() -> PrisonMessageFixture.invalidBatch(List.of("Only one")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid-batch fixture requires exactly two names");
    }
}
