package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.common.exceptions.bespoke.BusinessRuleViolationException;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.Defendant;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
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
class AbstractDocumentElementsMappingServiceTest {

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

    private DocumentContext context;
    private TestMappingService service;
    private PartyEntity debtorParty;
    private PartyEntity defendantParty;
    private DebtorDetailEntity detail;

    @BeforeEach
    void setUp() {
        DocumentInstanceEntity instance = DocumentInstanceTestData.builder()
            .document(DocumentTestData.builder().documentSubject(DocumentSubject.CREDITOR)
                .documentElements(List.of())
                .build())
            .businessUnit(BusinessUnitTestData.builder()
                .build())
            .build();
        context = new DocumentContext(instance);
        debtorParty = PartyTestData.builder()
            .partyId(111L)
            .build();
        defendantParty = PartyTestData.builder()
            .partyId(222L)
            .build();
        detail = DebtorDetailTestData.builder()
            .partyId(111L)
            .build();
        service = new TestMappingService();
        service.defendantAccount = DefendantAccountTestData.builder()
            .defendantAccountId(333L)
            .debtorParty(debtorParty)
            .defendantParty(defendantParty)
            .build();
    }

    @Nested
    class Generation {

        @Test
        void rejectsUnsupportedInstanceBeforeBuildingContext() {
            service.supported = false;

            assertThatThrownBy(() -> generate())
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessage("Only CREDITOR is implemented");
            assertThat(service.contextBuildCount).isZero();
            verifyNoCollaboratorInteractions();
        }

        @Test
        void skipsUnselectedElementsAndAssociatedLookups() {
            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .impositions(List.of())
                .build());
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(new PDPLInformation());
            assertThat(service.impositionLookupCount).isZero();
            assertThat(service.defendantLookupCount).isZero();
            verifyNoCollaboratorInteractions();
        }

        @Test
        void createsFreshOutputAndPdplForEveryInvocation() {
            GeneratedDocumentData first = generate();
            first.getPdplInformation().addDefendantAccountId(999L);

            GeneratedDocumentData second = generate();

            assertThat(second).isNotSameAs(first);
            assertThat(second.getDocumentData()).isNotSameAs(first.getDocumentData());
            assertThat(second.getPdplInformation()).isNotSameAs(first.getPdplInformation());
            assertThat(second.getPdplInformation()).usingRecursiveComparison().isEqualTo(new PDPLInformation());
            assertThat(service.contextBuildCount).isEqualTo(2);
        }

        @Test
        void assemblesAllElementsAndPreservesSharedPdplContributions() {
            select(DocumentElement.HEADER, DocumentElement.DOCUMENT, DocumentElement.ACCOUNT,
                DocumentElement.IMPOSITIONS, DocumentElement.DEBTOR);
            final Header header = new Header();
            DocumentHeaderEntity headerEntity = DocumentHeaderTestData.builder().build();
            final Document document = new Document(LocalDateTime.of(2026, 4, 16, 9, 30), null);
            Account account = new Account();
            final Debtor debtor = new Debtor();
            ImpositionEntity imposition = ImpositionTestData.builder()
                .build();
            final DocumentImposition mapped = new DocumentImposition();
            service.impositions = List.of(imposition);
            when(accountMapper.toAccount(service.defendantAccount, detail)).thenReturn(account);
            when(headerRepositoryService.getDocumentHeaderByBusinessUnitId((short) 55)).thenReturn(headerEntity);
            when(headerMapper.toHeader(headerEntity)).thenReturn(header);
            when(instanceMapper.toDocument(context.getDocumentInstanceEntity())).thenReturn(document);
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(detail);
            when(debtorMapper.toDebtor(eq(service.defendantAccount), eq(debtorParty), eq(detail), eq(defendantParty),
                any(PDPLInformation.class))).thenAnswer(call -> {
                PDPLInformation pdpl = call.getArgument(4);
                pdpl.addDefendantAccountId(333L);
                return debtor;
            });
            when(impositionMapper.toImposition(eq(imposition), any(PDPLInformation.class))).thenAnswer(call -> {
                PDPLInformation pdpl = call.getArgument(1);
                pdpl.addMinorCreditorId(444L);
                return mapped;
            });

            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .header(header)
                .document(document)
                .account(account)
                .debtor(debtor)
                .impositions(List.of(mapped))
                .build());
            PDPLInformation expected = new PDPLInformation();
            expected.addDefendantAccountId(333L);
            expected.addMinorCreditorId(444L);
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(expected);
        }
    }

    @Nested
    class DefendantElement {

        @Test
        void mapsAssociatedDefendantWithoutFetchingDebtorDetails() {
            select(DocumentElement.DEFENDANT);
            Defendant mapped = Defendant.builder().dateOfBirth(LocalDate.of(1985, 4, 6)).build();
            when(defendantMapper.toDefendant(defendantParty)).thenReturn(mapped);

            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .defendant(mapped).impositions(List.of()).build());
            PDPLInformation expected = new PDPLInformation();
            expected.addDefendantAccountId(333L);
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(expected);
            assertThat(context.getDefendantPartyEntity()).isSameAs(defendantParty);
            assertThat(service.impositionLookupCount).isZero();
            verifyNoInteractions(debtorDetailRepositoryService, debtorMapper, accountMapper, impositionMapper);
        }

        @Test
        void reusesPreloadedDefendantParty() {
            select(DocumentElement.DEFENDANT);
            PartyEntity cached = PartyTestData.organisationBuilder().build();
            context.setDefendantPartyEntity(cached);
            Defendant mapped = new Defendant();
            when(defendantMapper.toDefendant(cached)).thenReturn(mapped);

            assertThat(generate().getDocumentData().getDefendant()).isSameAs(mapped);
            assertThat(service.defendantLookupCount).isEqualTo(1);
            verifyNoInteractions(debtorDetailRepositoryService);
        }
    }

    @Nested
    class AccountElement {

        @Test
        void mapsDefendantAccountAndFetchesItsDebtorDetailWithoutImpositions() {
            select(DocumentElement.ACCOUNT);
            Account mapped = Account.builder().accountNumber("DEF123").build();
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(detail);
            when(accountMapper.toAccount(service.defendantAccount, detail)).thenReturn(mapped);

            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .account(mapped).impositions(List.of()).build());
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(new PDPLInformation());
            assertThat(service.impositionLookupCount).isZero();
            assertThat(context.getDebtorDetailEntity()).isSameAs(detail);
            verifyNoInteractions(headerRepositoryService, headerMapper, instanceMapper, debtorMapper, impositionMapper);
        }

        @Test
        void reusesPreloadedDebtorDetail() {
            select(DocumentElement.ACCOUNT);
            context.setDebtorDetailEntity(detail);
            Account mapped = Account.builder().accountNumber("DEF123").build();
            when(accountMapper.toAccount(service.defendantAccount, detail)).thenReturn(mapped);

            assertThat(generate().getDocumentData().getAccount()).isSameAs(mapped);
            assertThat(service.defendantLookupCount).isEqualTo(1);
            verifyNoInteractions(debtorDetailRepositoryService);
        }
    }

    @Nested
    class HeaderAndDocument {

        @Test
        void fetchesHeaderUsingContextBusinessUnit() {
            select(DocumentElement.HEADER);
            DocumentHeaderEntity entity = DocumentHeaderTestData.builder().build();
            Header header = new Header();
            when(headerRepositoryService.getDocumentHeaderByBusinessUnitId((short) 55)).thenReturn(entity);
            when(headerMapper.toHeader(entity)).thenReturn(header);

            assertThat(generate().getDocumentData().getHeader()).isSameAs(header);
            verifyNoInteractions(debtorDetailRepositoryService, debtorMapper, impositionMapper, instanceMapper);
        }

        @Test
        void propagatesMissingHeaderWithoutInvokingMapper() {
            select(DocumentElement.HEADER);
            IllegalArgumentException failure = new IllegalArgumentException("Header missing");
            when(headerRepositoryService.getDocumentHeaderByBusinessUnitId((short) 55)).thenThrow(failure);

            assertThatThrownBy(() -> generate()).isSameAs(failure);
            verifyNoInteractions(headerMapper, instanceMapper, debtorMapper, impositionMapper);
        }

        @Test
        void mapsOriginalDocumentInstance() {
            select(DocumentElement.DOCUMENT);
            Document mapped = new Document(LocalDateTime.of(2026, 4, 16, 9, 30), null);
            when(instanceMapper.toDocument(context.getDocumentInstanceEntity())).thenReturn(mapped);

            assertThat(generate().getDocumentData().getDocument()).isSameAs(mapped);
            verifyNoInteractions(headerRepositoryService, debtorDetailRepositoryService,
                headerMapper, impositionMapper, debtorMapper);
        }
    }

    @Nested
    class Impositions {

        @Test
        void mapsEveryImpositionInOrderUsingReturnedPdplInstance() {
            select(DocumentElement.IMPOSITIONS);
            ImpositionEntity first = ImpositionTestData.builder()
                .build();
            ImpositionEntity second = ImpositionTestData.builder()
                .impositionId(456L)
                .build();
            service.impositions = List.of(first, second);
            DocumentImposition firstMapped = DocumentImposition.builder()
                .offenceNumber("FIRST")
                .build();
            DocumentImposition secondMapped = DocumentImposition.builder()
                .offenceNumber("SECOND")
                .build();
            when(impositionMapper.toImposition(eq(first), any(PDPLInformation.class))).thenReturn(firstMapped);
            when(impositionMapper.toImposition(eq(second), any(PDPLInformation.class))).thenReturn(secondMapped);

            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData().getImpositions()).containsExactly(firstMapped, secondMapped);
            ArgumentCaptor<PDPLInformation> pdpl = ArgumentCaptor.forClass(PDPLInformation.class);
            verify(impositionMapper).toImposition(eq(first), pdpl.capture());
            verify(impositionMapper).toImposition(eq(second), pdpl.capture());
            assertThat(pdpl.getAllValues())
                .allSatisfy(value -> assertThat(value).isSameAs(result.getPdplInformation()));
            assertThat(service.impositionLookupCount).isEqualTo(1);
        }

        @Test
        void returnsEmptyListForSelectedElementWithNoAssociatedImpositions() {
            select(DocumentElement.IMPOSITIONS);

            assertThat(generate().getDocumentData().getImpositions()).isEmpty();
            verifyNoInteractions(impositionMapper);
        }
    }

    @Nested
    class DebtorContext {

        @Test
        void fetchesAndCachesPartiesAndDetailForDebtorParty() {
            select(DocumentElement.DEBTOR);
            Debtor mapped = new Debtor();
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(detail);
            when(debtorMapper.toDebtor(eq(service.defendantAccount), eq(debtorParty), eq(detail), eq(defendantParty),
                any(PDPLInformation.class))).thenReturn(mapped);

            GeneratedDocumentData result = generate();

            assertThat(result.getDocumentData().getDebtor()).isSameAs(mapped);
            assertThat(context.getDebtorPartyEntity()).isSameAs(debtorParty);
            assertThat(context.getDefendantPartyEntity()).isSameAs(defendantParty);
            assertThat(context.getDebtorDetailEntity()).isSameAs(detail);
            ArgumentCaptor<PDPLInformation> pdpl = ArgumentCaptor.forClass(PDPLInformation.class);
            verify(debtorMapper).toDebtor(eq(service.defendantAccount), eq(debtorParty), eq(detail),
                eq(defendantParty), pdpl.capture());
            assertThat(pdpl.getValue()).isSameAs(result.getPdplInformation());
        }

        @Test
        void reusesPreloadedContextPartiesAndDetail() {
            select(DocumentElement.DEBTOR);
            PartyEntity cachedDebtor = PartyTestData.builder()
                .partyId(555L)
                .build();
            PartyEntity cachedDefendant = PartyTestData.builder()
                .partyId(666L)
                .build();
            DebtorDetailEntity cachedDetail = DebtorDetailTestData.builder()
                .partyId(555L)
                .build();
            context.setDebtorPartyEntity(cachedDebtor);
            context.setDefendantPartyEntity(cachedDefendant);
            context.setDebtorDetailEntity(cachedDetail);
            Debtor mapped = new Debtor();
            when(debtorMapper.toDebtor(eq(service.defendantAccount), eq(cachedDebtor), eq(cachedDetail),
                eq(cachedDefendant), any(PDPLInformation.class))).thenReturn(mapped);

            assertThat(generate().getDocumentData().getDebtor()).isSameAs(mapped);
            assertThat(service.defendantLookupCount).isEqualTo(1);
            verifyNoInteractions(debtorDetailRepositoryService);
        }

        @Test
        void reusesFetchedContextDataOnSubsequentMapping() {
            select(DocumentElement.DEBTOR);
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenReturn(detail);

            generate();
            int firstLookupCount = service.defendantLookupCount;
            generate();

            verify(debtorDetailRepositoryService).findByPartyIdOrThrow(111L);
            assertThat(service.defendantLookupCount).isEqualTo(firstLookupCount + 1);
        }

        @ParameterizedTest
        @EnumSource(value = DocumentElement.class, names = {"ACCOUNT", "DEBTOR"})
        void propagatesDebtorDetailFailureWithoutInvokingMapper(DocumentElement element) {
            select(element);
            IllegalArgumentException failure = new IllegalArgumentException("Debtor detail missing");
            when(debtorDetailRepositoryService.findByPartyIdOrThrow(111L)).thenThrow(failure);

            assertThatThrownBy(() -> generate()).isSameAs(failure);
            verifyNoInteractions(debtorMapper, accountMapper);
        }
    }

    private GeneratedDocumentData generate() {
        return service.generateDocumentData(context.getDocumentInstanceEntity());
    }

    private void select(DocumentElement... elements) {
        context.getDocumentEntity().setDocumentElements(List.of(elements));
    }

    private void verifyNoCollaboratorInteractions() {
        verifyNoInteractions(headerRepositoryService, debtorDetailRepositoryService,
            headerMapper, instanceMapper, impositionMapper, debtorMapper, accountMapper, defendantMapper);
    }

    private class TestMappingService extends AbstractDocumentElementsMappingService<DocumentContext> {

        private boolean supported = true;
        private List<ImpositionEntity> impositions = List.of();
        private DefendantAccountEntity defendantAccount;
        private int contextBuildCount;
        private int impositionLookupCount;
        private int defendantLookupCount;

        private TestMappingService() {
            super(headerRepositoryService, debtorDetailRepositoryService,
                headerMapper, instanceMapper, impositionMapper, debtorMapper, accountMapper, defendantMapper);
        }

        @Override
        public boolean supports(DocumentInstanceEntity instance) {
            return supported;
        }

        @Override
        protected DocumentContext buildContext(DocumentInstanceEntity instance) {
            contextBuildCount++;
            return context;
        }

        @Override
        protected List<ImpositionEntity> getOrFetchAssociatedImpositions(DocumentContext documentContext) {
            impositionLookupCount++;
            return impositions;
        }

        @Override
        protected DefendantAccountEntity getOrFetchAssociatedDefendantAccountEntity(DocumentContext documentContext) {
            defendantLookupCount++;
            return defendantAccount;
        }
    }
}
