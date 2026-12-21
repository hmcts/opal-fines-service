package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.common.exceptions.bespoke.BusinessRuleViolationException;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.DocumentSubject;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;
import uk.gov.hmcts.opal.testdata.DocumentTestData;

@ExtendWith(MockitoExtension.class)
class DocumentElementsMappingServiceRoutingTest {

    @Mock
    private CreditorDocumentElementsMappingService creditorMappingService;

    @InjectMocks
    private DocumentElementsMappingService service;

    @Test
    void generateDocumentData_delegatesToSupportingMapperAndReturnsItsResult() {
        DocumentInstanceEntity instance = documentInstance(DocumentSubject.CREDITOR);
        PDPLInformation pdpl = new PDPLInformation();
        pdpl.addDefendantAccountId(123L);
        GeneratedDocumentData expected = new GeneratedDocumentData(new DocumentData(), pdpl);
        when(creditorMappingService.supports(instance)).thenReturn(true);
        when(creditorMappingService.generateDocumentData(instance)).thenReturn(expected);

        GeneratedDocumentData result = service.generateDocumentData(instance);

        assertThat(result).isSameAs(expected);
        InOrder calls = inOrder(creditorMappingService);
        calls.verify(creditorMappingService).supports(instance);
        calls.verify(creditorMappingService).generateDocumentData(instance);
    }

    @ParameterizedTest
    @EnumSource(DocumentSubject.class)
    void generateDocumentData_rejectsDocumentWhenNoMapperSupportsIt(DocumentSubject subject) {
        DocumentInstanceEntity instance = documentInstance(subject);
        when(creditorMappingService.supports(instance)).thenReturn(false);

        assertThatThrownBy(() -> service.generateDocumentData(instance))
            .isInstanceOf(BusinessRuleViolationException.class)
            .hasMessage("No mapping service found for document subject: " + subject);
        verify(creditorMappingService).supports(instance);
        verify(creditorMappingService, never()).generateDocumentData(instance);
    }

    @Test
    void generateDocumentData_propagatesSelectedMapperFailure() {
        DocumentInstanceEntity instance = documentInstance(DocumentSubject.CREDITOR);
        IllegalStateException failure = new IllegalStateException("Mapping failed");
        when(creditorMappingService.supports(instance)).thenReturn(true);
        when(creditorMappingService.generateDocumentData(instance)).thenThrow(failure);

        assertThatThrownBy(() -> service.generateDocumentData(instance)).isSameAs(failure);
        verify(creditorMappingService).generateDocumentData(instance);
    }

    private DocumentInstanceEntity documentInstance(DocumentSubject subject) {
        return DocumentInstanceTestData.builder()
            .document(DocumentTestData.builder()
                .documentSubject(subject)
                .build())
            .build();
    }
}
