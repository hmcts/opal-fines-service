package uk.gov.hmcts.opal.service.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;
import uk.gov.hmcts.opal.repository.DocumentHeaderRepository;
import uk.gov.hmcts.opal.testdata.DocumentHeaderTestData;

@ExtendWith(MockitoExtension.class)
class DocumentHeaderRepositoryServiceTest {

    @Mock
    private DocumentHeaderRepository documentHeaderRepository;

    @InjectMocks
    private DocumentHeaderRepositoryService documentHeaderRepositoryService;

    @Test
    void getDocumentHeaderByBusinessUnitId_returnsExistingHeader() {
        short businessUnitId = 55;
        DocumentHeaderEntity header = DocumentHeaderTestData.builder().businessUnitId(businessUnitId).build();
        when(documentHeaderRepository.findById(businessUnitId)).thenReturn(Optional.of(header));

        DocumentHeaderEntity result = documentHeaderRepositoryService.getDocumentHeaderByBusinessUnitId(businessUnitId);

        assertThat(result).isSameAs(header);
        verify(documentHeaderRepository).findById(businessUnitId);
    }

    @Test
    void getDocumentHeaderByBusinessUnitId_throwsWhenHeaderIsMissing() {
        short businessUnitId = 971;
        when(documentHeaderRepository.findById(businessUnitId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> documentHeaderRepositoryService.getDocumentHeaderByBusinessUnitId(businessUnitId))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Document header not found: business unit id971");
        verify(documentHeaderRepository).findById(businessUnitId);
    }
}
