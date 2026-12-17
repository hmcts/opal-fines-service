package uk.gov.hmcts.opal.service.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.config.ObjectMapperConfiguration;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;

class StoredReportContentTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void whenSerialized_canBeDeserialized_happyPath() throws Exception {
        StoredReportContent storedReportContent = StoredReportContent.builder()
            .reportData(Map.of("rows", 2))
            .reportMetaData(new ReportMetaData(List.of()))
            .build();

        String serialized = objectMapper.writeValueAsString(storedReportContent);
        StoredReportContent actual = objectMapper.readValue(serialized, StoredReportContent.class);

        assertThat(actual).usingRecursiveComparison().isEqualTo(storedReportContent);
    }


    @Nested
    class StoredContentSpringTest {

        private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(ObjectMapperConfiguration.class);

        @Test
        void populatedMetadata_deserializesUsingSpringMapper() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                ObjectMapper mapper = context.getBean(ObjectMapper.class);

                String json = """
                       {
                         "reportData": {"rows": 2},
                         "reportMetaData": {
                           "pdpoPartyIds": [
                             {"id": "12345", "type": "DEFENDANT_ACCOUNT"}
                           ]
                         }
                       }
                    """;

                StoredReportContent actual = mapper.readValue(json, StoredReportContent.class);

                assertThat(actual.getReportData()).isEqualTo(Map.of("rows", 2));
                assertThat(actual.getReportMetaData().getPdpoPartyIds())
                    .containsExactly(
                        new ParticipantIdentifier(
                            "12345", PdplIdentifierType.DEFENDANT_ACCOUNT));
            });

        }
    }
}
