package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.common.exceptions.bespoke.BusinessRuleViolationException;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.DocumentSubject;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.mapper.document.DocumentAccountMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDebtorMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDefendantMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentHeaderMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentImpositionMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentInstanceMapper;
import uk.gov.hmcts.opal.service.ImpositionService;
import uk.gov.hmcts.opal.service.persistence.DebtorDetailRepositoryService;
import uk.gov.hmcts.opal.service.persistence.DocumentHeaderRepositoryService;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.DebtorDetailTestData;
import uk.gov.hmcts.opal.testdata.DefendantAccountTestData;
import uk.gov.hmcts.opal.testdata.DocumentHeaderTestData;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;
import uk.gov.hmcts.opal.testdata.DocumentTestData;
import uk.gov.hmcts.opal.testdata.ImpositionTestData;
import uk.gov.hmcts.opal.testdata.PartyTestData;

@ExtendWith(MockitoExtension.class)
class CreditorDocumentElementsMappingServiceTest {

    @Mock
    private DocumentHeaderRepositoryService headerRepositoryService;
    @Mock
    private DebtorDetailRepositoryService debtorDetailRepositoryService;
    @Mock
    private DocumentHeaderMapper headerMapper;
    @Mock
    private DocumentInstanceMapper instanceMapper;
    @Mock
    private DocumentImpositionMapper impositionMapper;
    @Mock
    private DocumentDebtorMapper debtorMapper;
    @Mock
    private DocumentAccountMapper accountMapper;
    @Mock
    private DocumentDefendantMapper defendantMapper;
    @Mock
    private ImpositionService impositionService;

    @InjectMocks
    private CreditorDocumentElementsMappingService service;

    private PartyEntity debtorParty;
    private PartyEntity defendantParty;
    private DefendantAccountEntity defendantAccount;
    private DebtorDetailEntity debtorDetail;
    private ImpositionEntity imposition;

    @BeforeEach
    void setUp() {
        debtorParty = PartyTestData.builder()
            .partyId(111L)
            .build();
        defendantParty = PartyTestData.builder()
            .partyId(222L)
            .build();
        defendantAccount = DefendantAccountTestData.builder()
            .defendantAccountId(333L)
            .debtorParty(debtorParty)
            .defendantParty(defendantParty)
            .build();
        debtorDetail = DebtorDetailTestData.builder()
            .partyId(111L)
            .build();
        imposition = ImpositionTestData.builder()
            .defendantAccount(defendantAccount)
            .build();
    }

    @Nested
    class Supports {

        @Test
        void acceptsCreditorDocumentAssociatedWithImposition() {
            assertThat(service.supports(instance())).isTrue();
        }

        @ParameterizedTest
        @EnumSource(value = AssociatedRecordType.class, names = "IMPOSITIONS", mode = EnumSource.Mode.EXCLUDE)
        void rejectsOtherAssociatedRecordTypes(AssociatedRecordType type) {
            DocumentInstanceEntity instance = instance();
            instance.setAssociatedRecordType(type);

            assertThat(service.supports(instance)).isFalse();
        }

        @ParameterizedTest
        @EnumSource(value = DocumentSubject.class, names = "DEBTOR")
        @NullSource
        void rejectsOtherOrMissingSubjects(DocumentSubject subject) {
            DocumentInstanceEntity instance = instance();
            instance.getDocument().setDocumentSubject(subject);

            assertThat(service.supports(instance)).isFalse();
        }
    }

    @Nested
    class GenerateDocumentData {

        @ParameterizedTest
        @CsvSource({"DEBTOR, IMPOSITIONS", "CREDITOR, DEFENDANT_ACCOUNTS"})
        void rejectsUnsupportedDocumentsBeforeFetchingData(DocumentSubject subject, AssociatedRecordType type) {
            DocumentInstanceEntity instance = instance(DocumentElement.ACCOUNT);
            instance.getDocument().setDocumentSubject(subject);
            instance.setAssociatedRecordType(type);

            assertThatThrownBy(() -> service.generateDocumentData(instance))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessage("Only CREDITOR is implemented");
            verifyNoCollaboratorInteractions();
        }

        @Test
        void returnsEmptyDataWhenNoElementsAreSelected() {
            GeneratedDocumentData result = service.generateDocumentData(instance());

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .impositions(List.of())
                .build());
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(new PDPLInformation());
            verifyNoCollaboratorInteractions();
        }

        @Test
        void mapsDocumentWithoutFetchingAssociatedData() {
            DocumentInstanceEntity instance = instance(DocumentElement.DOCUMENT);
            Document document = new Document(LocalDateTime.of(2026, 4, 16, 9, 30), null);
            when(instanceMapper.toDocument(instance)).thenReturn(document);

            GeneratedDocumentData result = service.generateDocumentData(instance);

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .document(document)
                .impositions(List.of())
                .build());
            verifyNoInteractions(headerRepositoryService, debtorDetailRepositoryService, impositionService,
                headerMapper, debtorMapper, impositionMapper, accountMapper);
        }

        @Test
        void fetchesHeaderForDocumentBusinessUnitWithoutFetchingImposition() {
            DocumentHeaderEntity entity = DocumentHeaderTestData.builder().build();
            Header header = Header.builder()
                .unitPostcode("TE1 1ST")
                .build();
            when(headerRepositoryService.getDocumentHeaderByBusinessUnitId((short) 55)).thenReturn(entity);
            when(headerMapper.toHeader(entity)).thenReturn(header);

            GeneratedDocumentData result = service.generateDocumentData(instance(DocumentElement.HEADER));

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .header(header)
                .impositions(List.of())
                .build());
            verifyNoInteractions(impositionService, debtorDetailRepositoryService,
                instanceMapper, debtorMapper, impositionMapper, accountMapper);
        }

        @Test
        void mapsAccountFromAssociatedDefendantAccountAndDebtorDetails() {
            Account account = Account.builder()
                .accountNumber("CR123")
                .build();
            when(impositionService.getImpositionById(123L)).thenReturn(imposition);
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(debtorDetail);
            when(accountMapper.toAccount(defendantAccount, debtorDetail)).thenReturn(account);

            GeneratedDocumentData result = service.generateDocumentData(instance(DocumentElement.ACCOUNT));

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .account(account)
                .impositions(List.of())
                .build());
            verifyNoInteractions(headerRepositoryService,
                headerMapper, instanceMapper, debtorMapper, impositionMapper);
        }

        @Test
        void mapsImpositionAndPassesReturnedPdplToMapper() {
            DocumentImposition mapped = DocumentImposition.builder()
                .offenceNumber("TEST")
                .build();
            when(impositionService.getImpositionById(123L)).thenReturn(imposition);
            when(impositionMapper.toImposition(eq(imposition), any(PDPLInformation.class))).thenReturn(mapped);

            GeneratedDocumentData result = service.generateDocumentData(instance(DocumentElement.IMPOSITIONS));

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .impositions(List.of(mapped))
                .build());
            ArgumentCaptor<PDPLInformation> pdpl = ArgumentCaptor.forClass(PDPLInformation.class);
            verify(impositionMapper).toImposition(eq(imposition), pdpl.capture());
            assertThat(pdpl.getValue()).isSameAs(result.getPdplInformation());
            verifyNoInteractions(headerRepositoryService, debtorDetailRepositoryService,
                headerMapper, instanceMapper, debtorMapper, accountMapper);
        }

        @Test
        void mapsDebtorUsingAssociatedAccountPartiesAndDebtorPartyDetail() {
            Debtor debtor = new Debtor();
            when(impositionService.getImpositionById(123L)).thenReturn(imposition);
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(debtorDetail);
            when(debtorMapper.toDebtor(eq(defendantAccount), eq(debtorParty), eq(debtorDetail), eq(defendantParty),
                any(PDPLInformation.class))).thenReturn(debtor);

            GeneratedDocumentData result = service.generateDocumentData(instance(DocumentElement.DEBTOR));

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .debtor(debtor)
                .impositions(List.of())
                .build());
            ArgumentCaptor<PDPLInformation> pdpl = ArgumentCaptor.forClass(PDPLInformation.class);
            verify(debtorMapper).toDebtor(eq(defendantAccount), eq(debtorParty), eq(debtorDetail),
                eq(defendantParty), pdpl.capture());
            assertThat(pdpl.getValue()).isSameAs(result.getPdplInformation());
            verifyNoInteractions(headerRepositoryService, headerMapper, instanceMapper,
                impositionMapper, accountMapper);
        }

        @Test
        void mapsAllElementsReusingImpositionAndCombiningPdpl() {
            DocumentInstanceEntity instance = instance(DocumentElement.DOCUMENT, DocumentElement.HEADER,
                DocumentElement.ACCOUNT, DocumentElement.IMPOSITIONS, DocumentElement.DEBTOR);
            DocumentHeaderEntity headerEntity = DocumentHeaderTestData.builder().build();
            Header header = new Header();
            Account account = new Account();
            Debtor debtor = new Debtor();
            DocumentImposition mappedImposition = new DocumentImposition();
            Document document = new Document();
            when(headerRepositoryService.getDocumentHeaderByBusinessUnitId((short) 55)).thenReturn(headerEntity);
            when(headerMapper.toHeader(headerEntity)).thenReturn(header);
            when(impositionService.getImpositionById(123L)).thenReturn(imposition);
            when(accountMapper.toAccount(defendantAccount, debtorDetail)).thenReturn(account);
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(debtorDetail);
            when(debtorMapper.toDebtor(eq(defendantAccount), eq(debtorParty), eq(debtorDetail), eq(defendantParty),
                any(PDPLInformation.class))).thenAnswer(call -> {
                PDPLInformation pdpl = call.getArgument(4);
                pdpl.addDefendantAccountId(333L);
                pdpl.addParentGuardianPartyId(111L);
                return debtor;
            });
            when(impositionMapper.toImposition(eq(imposition), any(PDPLInformation.class))).thenAnswer(call -> {
                PDPLInformation pdpl = call.getArgument(1);
                pdpl.addMinorCreditorId(444L);
                return mappedImposition;
            });
            when(instanceMapper.toDocument(instance)).thenReturn(document);

            GeneratedDocumentData result = service.generateDocumentData(instance);

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .header(header)
                .account(account)
                .debtor(debtor)
                .impositions(List.of(mappedImposition))
                .document(document)
                .build());
            PDPLInformation expected = new PDPLInformation();
            expected.addDefendantAccountId(333L);
            expected.addParentGuardianPartyId(111L);
            expected.addMinorCreditorId(444L);
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(expected);
            verify(impositionService).getImpositionById(123L);
            verify(debtorDetailRepositoryService).findByPartyIdOrThrow(111L);
        }

        @Test
        void doesNotReuseFetchedDataAcrossGenerationCalls() {
            DocumentInstanceEntity instance = instance(DocumentElement.ACCOUNT);
            ImpositionEntity updated = ImpositionTestData.builder()
                .defendantAccount(DefendantAccountTestData.builder()
                    .debtorParty(debtorParty).defendantParty(defendantParty).build())
                .build();
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(debtorDetail);
            Account first = Account.builder()
                .accountNumber("First")
                .build();
            Account second = Account.builder()
                .accountNumber("Second")
                .build();
            when(impositionService.getImpositionById(123L)).thenReturn(imposition, updated);
            when(accountMapper.toAccount(same(defendantAccount), same(debtorDetail))).thenReturn(first);
            when(accountMapper.toAccount(same(updated.getDefendantAccount()), same(debtorDetail))).thenReturn(second);

            GeneratedDocumentData firstResult = service.generateDocumentData(instance);
            GeneratedDocumentData secondResult = service.generateDocumentData(instance);

            assertThat(firstResult.getDocumentData().getAccount()).isSameAs(first);
            assertThat(secondResult.getDocumentData().getAccount()).isSameAs(second);
            assertThat(firstResult.getPdplInformation()).isNotSameAs(secondResult.getPdplInformation());
            verify(impositionService, times(2)).getImpositionById(123L);
        }

        @ParameterizedTest
        @EnumSource(value = DocumentElement.class, names = {"ACCOUNT", "DEBTOR", "DEFENDANT", "IMPOSITIONS"})
        void propagatesAssociatedImpositionLookupFailure(DocumentElement element) {
            IllegalArgumentException failure = new IllegalArgumentException("Imposition not found for id: 123");
            when(impositionService.getImpositionById(123L)).thenThrow(failure);

            assertThatThrownBy(() -> service.generateDocumentData(instance(element))).isSameAs(failure);
            verifyNoInteractions(headerMapper, instanceMapper, debtorMapper, impositionMapper, accountMapper,
                headerRepositoryService, debtorDetailRepositoryService);
        }
    }

    private DocumentInstanceEntity instance(DocumentElement... elements) {
        return DocumentInstanceTestData.builder()
            .documentInstanceId(456L)
            .document(DocumentTestData.builder()
                .documentSubject(DocumentSubject.CREDITOR)
                .documentElements(List.of(elements))
                .build())
            .businessUnit(BusinessUnitTestData.builder()
                .build())
            .associatedRecordType(AssociatedRecordType.IMPOSITIONS)
            .associatedRecordId(123L)
            .build();
    }

    private void verifyNoCollaboratorInteractions() {
        verifyNoInteractions(headerRepositoryService, debtorDetailRepositoryService, impositionService,
            headerMapper, instanceMapper, debtorMapper, impositionMapper, accountMapper, defendantMapper);
    }
}
