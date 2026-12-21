package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;

class DocumentInstanceMapperTest {

    private final DocumentInstanceMapper mapper = Mappers.getMapper(DocumentInstanceMapper.class);

    @Test
    void toDocument_mapsGeneratedAndDownloadedTimesWithoutUsingRequestedTime() {
        LocalDateTime generated = LocalDateTime.of(2026, 4, 16, 9, 30, 45, 123456000);
        LocalDateTime downloaded = generated.plusDays(1);
        DocumentInstanceEntity source = DocumentInstanceTestData.builder()
            .requestedAt(generated.minusDays(1))
            .generatedAt(generated)
            .downloadedAt(downloaded)
            .build();

        assertThat(mapper.toDocument(source)).isEqualTo(new Document(generated, downloaded));
    }

    @Test
    void toDocument_preservesMissingDownloadedTime() {
        LocalDateTime generated = LocalDateTime.of(2026, 4, 16, 9, 30);

        assertThat(mapper.toDocument(DocumentInstanceTestData.builder()
            .generatedAt(generated)
            .build()))
            .isEqualTo(new Document(generated, null));
    }

    @Test
    void toDocument_doesNotSubstituteRequestedTimeForMissingGeneratedTime() {
        assertThat(mapper.toDocument(DocumentInstanceTestData.builder()
            .requestedAt(LocalDateTime.MIN)
            .build()))
            .isEqualTo(new Document(null, null));
    }

    @Test
    void toDocument_returnsNullForNullSource() {
        assertThat(mapper.toDocument(null)).isNull();
    }
}
