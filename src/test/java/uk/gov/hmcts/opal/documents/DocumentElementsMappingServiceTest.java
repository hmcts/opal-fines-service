package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.LocalisedText;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentSubject;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.entity.offence.OffenceLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.mapper.document.DocumentAccountMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDebtorMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentHeaderMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentImpositionMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentInstanceMapper;
import uk.gov.hmcts.opal.service.ImpositionService;
import uk.gov.hmcts.opal.service.persistence.DebtorDetailRepositoryService;
import uk.gov.hmcts.opal.service.persistence.DocumentHeaderRepositoryService;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;
import uk.gov.hmcts.opal.testdata.DocumentTestData;

class DocumentElementsMappingServiceTest {

    private DocumentElementsMappingService service;
    private ImpositionEntity imposition;

    @BeforeEach
    void setUp() {
        ImpositionService impositionService = mock(ImpositionService.class);
        service = new DocumentElementsMappingService(new CreditorDocumentElementsMappingService(
            mock(DocumentHeaderRepositoryService.class), mock(DebtorDetailRepositoryService.class),
            Mappers.getMapper(DocumentHeaderMapper.class), Mappers.getMapper(DocumentInstanceMapper.class),
            Mappers.getMapper(DocumentImpositionMapper.class), Mappers.getMapper(DocumentDebtorMapper.class),
            Mappers.getMapper(DocumentAccountMapper.class), impositionService));
        imposition = ImpositionEntity.builder()
            .imposedDate(LocalDateTime.of(2026, 4, 16, 9, 30, 45))
            .result(ResultLegacyEntity.builder().resultTitle("English result").build())
            .offenceCode("STORED")
            .offenceTitle("Stored offence")
            .creditorAccount(CreditorAccountEntity.builder()
                .creditorAccountId(123L)
                .creditorAccountType(CreditorAccountType.MN)
                .minorCreditorParty(PartyEntity.builder().organisation(true).organisationName("Test creditor").build())
                .build())
            .build();
        when(impositionService.getImpositionById(456L)).thenReturn(imposition);
    }

    @Test
    void generateDocumentData_preservesImposedDateTime() {
        var date = generateDocumentData().getDocumentData().getImpositions().getFirst().getDate();

        assertThat(date).isEqualTo(LocalDateTime.of(2026, 4, 16, 9, 30, 45));
    }

    @Test
    void generateDocumentData_defaultsMissingWelshResultTitleToEnglish() {
        assertThat(generateDocumentData().getDocumentData().getImpositions().getFirst().getType())
            .isEqualTo(new LocalisedText("English result", "English result"));
    }

    @Test
    void generateDocumentData_defaultsMissingWelshLinkedOffenceTitleToEnglish() {
        imposition.setOffenceId(789L);
        imposition.setOffence(OffenceLegacyEntity.builder()
            .offenceId(789L).cjsCode("LINKED").offenceTitle("Linked offence").build());

        var mapped = generateDocumentData().getDocumentData().getImpositions().getFirst();

        assertThat(mapped.getOffenceNumber()).isEqualTo("LINKED");
        assertThat(mapped.getOffenceTitle()).isEqualTo(new LocalisedText("Linked offence", "Linked offence"));
    }

    @Test
    void generateDocumentData_usesStoredOffenceDetailsWhenOffenceIdIsNull() {
        var mapped = generateDocumentData().getDocumentData().getImpositions().getFirst();

        assertThat(mapped.getOffenceNumber()).isEqualTo("STORED");
        assertThat(mapped.getOffenceTitle()).isEqualTo(new LocalisedText("Stored offence", "Stored offence"));
    }

    private GeneratedDocumentData generateDocumentData() {
        return service.generateDocumentData(DocumentInstanceTestData.builder()
            .document(DocumentTestData.builder()
                .documentSubject(DocumentSubject.CREDITOR).documentElements(List.of(DocumentElement.IMPOSITIONS))
                .build())
            .associatedRecordType(AssociatedRecordType.IMPOSITIONS)
            .associatedRecordId(456L)
            .build());
    }
}
