package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.documents.model.Address;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.Defendant;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.documents.model.LocalisedText;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.AccountTransferEntity;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaType;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitType;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.debtordetail.Language;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderAddress;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.CreditorDocumentScenario;
import uk.gov.hmcts.opal.testdata.DocumentHeaderTestData;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;
import uk.gov.hmcts.opal.testdata.DocumentTestData;
import uk.gov.hmcts.opal.testdata.EntityManagerTestDataPersistence;
import uk.gov.hmcts.opal.testdata.TestData;

@DisplayName("Creditor document elements mapping integration tests")
@Rollback
class CreditorDocumentElementsMappingServiceIntegrationTest extends AbstractIntegrationTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private DocumentElementsMappingService documentElementsMappingService;

    @Nested
    @DisplayName("Document element")
    class DocumentElementTests {

        @Test
        @DisplayName("Generate document data containing only the Document element")
        void generateDocumentData_withOnlyDocumentElement_mapsDocumentDatesOnly() {
            LocalDateTime generatedAt = LocalDateTime.of(2026, 11, 2, 10, 15, 30);
            LocalDateTime downloadedAt = LocalDateTime.of(2026, 11, 3, 11, 20, 45);
            DocumentInstanceEntity documentInstance = creditorDocumentInstance(DocumentElement.DOCUMENT)
                .requestedAt(LocalDateTime.of(2026, 11, 1, 9, 0))
                .generatedAt(generatedAt)
                .downloadedAt(downloadedAt)
                .build();

            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(documentInstance);

            DocumentData documentData = result.getDocumentData();
            assertThat(documentData.getDocument()).isEqualTo(Document.builder()
                .generatedDate(generatedAt)
                .downloadedDate(downloadedAt)
                .build());
            assertOnlyElementPopulated(result, DocumentElement.DOCUMENT, new PDPLInformation());
        }
    }

    @Nested
    @DisplayName("Header element")
    @Transactional
    class HeaderElementTests {

        @Test
        @DisplayName("Generate document data containing only the Header element")
        void generateDocumentData_withOnlyHeaderElement_mapsBusinessUnitHeaderOnly() {
            TestData data = new TestData(new EntityManagerTestDataPersistence(entityManager));
            BusinessUnitEntity businessUnit = data.save(BusinessUnitTestData.builder()
                .businessUnitName("Header Test Unit").businessUnitCode("HDT")
                .businessUnitType(BusinessUnitType.AREA)
                .welshLanguage(true).build());
            persistDocumentHeader(businessUnit);
            DocumentInstanceEntity documentInstance = creditorDocumentInstance(DocumentElement.HEADER)
                .businessUnit(businessUnit)
                .build();

            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(documentInstance);

            DocumentData documentData = result.getDocumentData();
            assertThat(documentData.getHeader()).isEqualTo(expectedHeader());
            assertOnlyElementPopulated(result, DocumentElement.HEADER, new PDPLInformation());
        }
    }

    @Nested
    @DisplayName("Impositions element")
    @Transactional
    class ImpositionsElementTests {

        @Test
        @DisplayName("Generate only Impositions with a major creditor and a referenced offence")
        void generateDocumentData_withOnlyImpositionsElement_mapsMajorCreditorAndReferencedOffence() {
            CreditorDocumentScenario scenario = persistScenario(false);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.IMPOSITIONS)
                    .associatedRecordId(scenario.majorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getImpositions())
                .containsExactly(expectedMajorCreditorImposition().build());
            assertOnlyElementPopulated(result, DocumentElement.IMPOSITIONS, new PDPLInformation());
        }

        @Test
        @DisplayName("Generate only Impositions with a minor creditor and stored offence details")
        void generateDocumentData_withOnlyImpositionsElement_mapsMinorCreditorAndStoredOffence() {
            CreditorDocumentScenario scenario = persistScenario(false);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.IMPOSITIONS)
                    .associatedRecordId(scenario.minorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getImpositions()).containsExactly(expectedMinorCreditorImposition());
            PDPLInformation expectedPdplInformation = new PDPLInformation();
            expectedPdplInformation.addMinorCreditorId(scenario.minorCreditor().getCreditorAccountId());
            assertOnlyElementPopulated(result, DocumentElement.IMPOSITIONS, expectedPdplInformation);
        }

        @Test
        @DisplayName("Generate Impositions using English titles when Welsh result and linked offence titles are absent")
        void generateDocumentData_withMissingWelshTitles_defaultsToEnglishTitles() {
            CreditorDocumentScenario scenario = persistScenario(false, true);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.IMPOSITIONS)
                    .associatedRecordId(scenario.majorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getImpositions()).containsExactly(expectedMajorCreditorImposition()
                .type(new LocalisedText("Imposition Graph Result", "Imposition Graph Result"))
                .offenceTitle(new LocalisedText("Imposition Graph Offence", "Imposition Graph Offence"))
                .build());
            assertOnlyElementPopulated(result, DocumentElement.IMPOSITIONS, new PDPLInformation());
        }

        private DocumentImposition.DocumentImpositionBuilder expectedMajorCreditorImposition() {
            return DocumentImposition.builder()
                .date(LocalDateTime.of(2026, 4, 16, 9, 30))
                .type(new LocalisedText("Imposition Graph Result", "Welsh result title"))
                .amount(new BigDecimal("-250.00"))
                .paid(new BigDecimal("25.00"))
                .balance(new BigDecimal("-225.00"))
                .offenceNumber("IG5510")
                .offenceTitle(new LocalisedText("Imposition Graph Offence", "Welsh offence title"))
                .creditor(DocumentImposition.Creditor.builder()
                    .name("Graph Major Creditor")
                    .accountNumber("IG551004")
                    .address(Address.builder()
                        .line1("2 Creditor Road")
                        .line2("Major line 2")
                        .line3("Major line 3")
                        .line4("Major line 4")
                        .line5("Major line 5")
                        .postcode("GT1 2MC").build())
                    .bankSortCode("112233")
                    .bankAccountNumber("12345678")
                    .bankAccountReference("IG-REF-01")
                    .build());
        }
    }

    @Nested
    @DisplayName("Account element")
    @Transactional
    class AccountElementTests {

        @ParameterizedTest(name = "Guardian is debtor: {0}")
        @ValueSource(booleans = {false, true})
        @DisplayName("Generate Account from defendant totals, its BU, debtor languages and latest transfer")
        void mapsDefendantAccountAndLatestTransfer(boolean guardianIsDebtor) {
            CreditorDocumentScenario scenario = persistScenario(false);
            DefendantAccountEntity selected = entityManager.find(DefendantAccountEntity.class,
                (guardianIsDebtor ? scenario.guardianAccount() : scenario.defendantAccount()).getDefendantAccountId());
            TestData data = new TestData(new EntityManagerTestDataPersistence(entityManager));
            BusinessUnitEntity accountUnit = data.save(BusinessUnitTestData.builder()
                .businessUnitName("Defendant account unit").businessUnitCode("DA").accountNumberSuffix("DF")
                .businessUnitType(BusinessUnitType.AREA).welshLanguage(false).build());
            selected.setBusinessUnit(accountUnit);
            selected.setAccountNumber("DEF-ACCOUNT");
            selected.setAmountImposed(new BigDecimal("500.00"));
            selected.setAmountPaid(new BigDecimal("125.00"));
            selected.setAccountBalance(new BigDecimal("350.00"));
            selected.setAccountNote1("Account note 1");
            selected.setAccountNote2("Account note 2");
            selected.setAccountNote3("Account note 3");
            selected.setSuspendedCommittalDate(LocalDate.of(2026, 3, 12));
            selected.setImposedHearingDate(LocalDate.of(2026, 2, 5));
            selected.setProsecutorCaseReference("TEST-CASE");
            DebtorDetailEntity detail = entityManager.find(DebtorDetailEntity.class,
                selected.getDebtorParty().getPartyId());
            detail.setDocumentLanguage(Language.WELSH_AND_ENGLISH);
            detail.setHearingLanguage(Language.ENGLISH);
            OpalLocalJusticeAreaEntity destination = data.save(OpalLocalJusticeAreaEntity.builder()
                .localJusticeAreaId(accountUnit.getBusinessUnitId()).name("Test destination")
                .addressLine1("Test address").ljaType(OpalLocalJusticeAreaType.LJA).build());
            persistTransfer(data, selected, destination, LocalDateTime.of(2026, 4, 1, 10, 0));
            persistTransfer(data, selected, destination, LocalDateTime.of(2026, 6, 5, 9, 30));
            persistTransfer(data, selected, destination, null);
            persistTransfer(data, selected, destination, LocalDateTime.of(2026, 5, 3, 18, 0));
            DefendantAccountEntity other = entityManager.find(DefendantAccountEntity.class,
                (guardianIsDebtor ? scenario.defendantAccount() : scenario.guardianAccount()).getDefendantAccountId());
            persistTransfer(data, other, destination, LocalDateTime.of(2026, 12, 1, 12, 0));
            entityManager.flush();
            entityManager.clear();
            DefendantAccountEntity reloaded = entityManager.find(DefendantAccountEntity.class,
                selected.getDefendantAccountId());
            assertThat(Hibernate.isInitialized(reloaded.getAccountTransfers())).isFalse();
            DocumentInstanceEntity instance = creditorDocumentInstance(DocumentElement.ACCOUNT)
                .associatedRecordId((guardianIsDebtor ? scenario.minorImposition() : scenario.majorImposition())
                    .getImpositionId())
                .businessUnit(scenario.businessUnit()).build();

            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(instance);

            assertThat(result.getDocumentData().getAccount()).isEqualTo(Account.builder()
                .buId(accountUnit.getBusinessUnitId()).buName("Defendant account unit").buCode("DA")
                .accountNumber("DEF-ACCOUNT").accountNumberSuffix("DF")
                .amountImposed(new BigDecimal("500.00")).amountPaid(new BigDecimal("125.00"))
                .balance(new BigDecimal("350.00"))
                .notes1("Account note 1").notes2("Account note 2").notes3("Account note 3")
                .suspendedCommittalDate(LocalDate.of(2026, 3, 12)).imposedHearingDate(LocalDate.of(2026, 2, 5))
                .prosecutorCaseReference("TEST-CASE").dateOfTransfer(LocalDate.of(2026, 6, 5))
                .documentLanguagePreference("CY").documentHearingPreference("EN").build());
            assertThat(Hibernate.isInitialized(reloaded.getAccountTransfers())).isTrue();
            assertOnlyElementPopulated(result, DocumentElement.ACCOUNT, new PDPLInformation());
        }

        private void persistTransfer(TestData data, DefendantAccountEntity account,
            OpalLocalJusticeAreaEntity destination, LocalDateTime initiatedDate) {
            data.save(AccountTransferEntity.builder().defendantAccount(account).businessUnit(account.getBusinessUnit())
                .destinationLjaId(destination.getLocalJusticeAreaId()).initiatedDate(initiatedDate).build());
        }
    }

    @Nested
    @DisplayName("Defendant element")
    @Transactional
    class DefendantElementTests {

        @ParameterizedTest(name = "Guardian debtor: {0}, organisation: {1}")
        @CsvSource({"false, false", "true, false", "false, true"})
        void mapsOnlyTheDefendantParty(boolean guardianIsDebtor, boolean organisation) {
            CreditorDocumentScenario scenario = persistScenario(organisation);
            DefendantAccountEntity account = entityManager.find(DefendantAccountEntity.class,
                (guardianIsDebtor ? scenario.guardianAccount() : scenario.defendantAccount()).getDefendantAccountId());
            PartyEntity party = account.getDefendantParty();
            party.setTitle(organisation ? null : "Dr");
            party.setForenames(organisation ? null : "Test");
            party.setSurname(organisation ? null : "Defendant");
            party.setOrganisation(organisation);
            party.setOrganisationName(organisation ? "Test Defendant Organisation" : null);
            party.setBirthDate(organisation ? null : LocalDate.of(1985, 4, 6));
            party.setAddressLine1("Defendant line 1");
            party.setAddressLine2("Defendant line 2");
            party.setAddressLine3("Defendant line 3");
            party.setAddressLine4("Defendant line 4");
            party.setAddressLine5("Defendant line 5");
            party.setPostcode("TE2 2ST");
            entityManager.flush();
            entityManager.clear();
            // Verify the persisted enum contract introduced by V1_5003.
            assertThat(entityManager.createNativeQuery(
                "SELECT CAST(CAST('DEFENDANT' AS t_document_element_enum) AS text)").getSingleResult())
                .isEqualTo("DEFENDANT");
            DocumentInstanceEntity instance = creditorDocumentInstance(DocumentElement.DEFENDANT)
                .associatedRecordId((guardianIsDebtor ? scenario.minorImposition() : scenario.majorImposition())
                    .getImpositionId()).build();

            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(instance);

            assertThat(result.getDocumentData().getDefendant()).isEqualTo(Defendant.builder()
                .organisation(organisation)
                .name(Defendant.Name.builder().title(organisation ? null : "Dr")
                    .forenames(organisation ? null : "Test").surname(organisation ? null : "Defendant")
                    .organisationName(organisation ? "Test Defendant Organisation" : null).build())
                .address(address("Defendant", "TE2 2ST"))
                .dateOfBirth(organisation ? null : LocalDate.of(1985, 4, 6)).build());
            PDPLInformation expectedPdpl = new PDPLInformation();
            expectedPdpl.addDefendantAccountId(account.getDefendantAccountId());
            assertOnlyElementPopulated(result, DocumentElement.DEFENDANT, expectedPdpl);
        }
    }

    @Nested
    @DisplayName("Debtor element")
    @Transactional
    class DebtorElementTests {

        @Test
        @DisplayName("Generate only Debtor when the defendant is the debtor")
        void generateDocumentData_withDefendantAsDebtor_mapsDebtorAndAliases() {
            CreditorDocumentScenario scenario = persistScenario(false);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.DEBTOR)
                    .associatedRecordId(scenario.majorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getDebtor()).isEqualTo(expectedDefendantDebtor().build());
            PDPLInformation expectedPdpl = new PDPLInformation();
            expectedPdpl.addDefendantAccountId(scenario.defendantAccount().getDefendantAccountId());
            assertOnlyElementPopulated(result, DocumentElement.DEBTOR, expectedPdpl);
        }

        @Test
        @DisplayName("Generate only Debtor when a parent or guardian is the debtor")
        void generateDocumentData_withGuardianAsDebtor_mapsGuardianAndSeparateDefendant() {
            CreditorDocumentScenario scenario = persistScenario(false);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.DEBTOR)
                    .associatedRecordId(scenario.minorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getDebtor()).isEqualTo(expectedGuardianDebtor());
            PDPLInformation expectedPdpl = new PDPLInformation();
            expectedPdpl.addDefendantAccountId(scenario.guardianAccount().getDefendantAccountId());
            expectedPdpl.addParentGuardianPartyId(scenario.guardian().getPartyId());
            assertOnlyElementPopulated(result, DocumentElement.DEBTOR, expectedPdpl);
        }

        @Test
        @DisplayName("Generate only Debtor for an organisation")
        void generateDocumentData_withOrganisationDebtor_mapsOrganisationAndAlias() {
            CreditorDocumentScenario scenario = persistScenario(true);
            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(
                creditorDocumentInstance(DocumentElement.DEBTOR)
                    .associatedRecordId(scenario.majorImposition().getImpositionId()).build());

            assertThat(result.getDocumentData().getDebtor()).isEqualTo(expectedDefendantDebtor()
                .isOrganisation(true)
                .name(Debtor.Name.builder().organisationName("Test Debtor Organisation").build())
                .birthDate(null).niNumber(null)
                .aliasName1("Test Organisation Alias")
                .defendant(Debtor.Defendant.builder()
                    .name(new Debtor.DefendantName())
                    .organisationName("Test Debtor Organisation").isDebtor(true).build())
                .build());
            PDPLInformation expectedPdpl = new PDPLInformation();
            expectedPdpl.addDefendantAccountId(scenario.defendantAccount().getDefendantAccountId());
            assertOnlyElementPopulated(result, DocumentElement.DEBTOR, expectedPdpl);
        }
    }

    @Nested
    @DisplayName("All elements")
    @Transactional
    class AllElementsTests {

        @Test
        @DisplayName("Generate all elements with a guardian debtor and minor creditor")
        void generateDocumentData_withAllElements_mapsCompleteDocumentAndCombinesPdpl() {
            CreditorDocumentScenario scenario = persistScenario(false);
            persistDocumentHeader(scenario.businessUnit());
            LocalDateTime generatedAt = LocalDateTime.of(2026, 11, 2, 10, 15, 30);
            LocalDateTime downloadedAt = LocalDateTime.of(2026, 11, 3, 11, 20, 45);
            DocumentInstanceEntity documentInstance = creditorDocumentInstance(
                DocumentElement.DOCUMENT, DocumentElement.HEADER, DocumentElement.ACCOUNT,
                DocumentElement.IMPOSITIONS, DocumentElement.DEBTOR, DocumentElement.DEFENDANT)
                .associatedRecordId(scenario.minorImposition().getImpositionId())
                .businessUnit(scenario.businessUnit())
                .generatedAt(generatedAt)
                .downloadedAt(downloadedAt)
                .build();

            GeneratedDocumentData result = documentElementsMappingService.generateDocumentData(documentInstance);

            assertThat(result.getDocumentData()).isEqualTo(DocumentData.builder()
                .document(Document.builder().generatedDate(generatedAt).downloadedDate(downloadedAt).build())
                .header(expectedHeader())
                .account(expectedAccount(scenario.businessUnit().getBusinessUnitId(),
                    "IG551008", new BigDecimal("-80.00"),
                    new BigDecimal("30.00"), new BigDecimal("-50.00")))
                .impositions(List.of(expectedMinorCreditorImposition()))
                .debtor(expectedGuardianDebtor())
                .defendant(Defendant.builder()
                    .name(Defendant.Name.builder().title("Mr").forenames("Test").surname("Defendant").build())
                    .address(Address.builder().line1("Line 1").line2("Line 2").line3("Line 3")
                        .line4("Line 4").line5("Line 5").postcode("TE1 1ST").build())
                    .dateOfBirth(LocalDate.of(2010, 4, 5)).build())
                .build());
            PDPLInformation expectedPdpl = new PDPLInformation();
            expectedPdpl.addDefendantAccountId(scenario.guardianAccount().getDefendantAccountId());
            expectedPdpl.addParentGuardianPartyId(scenario.guardian().getPartyId());
            expectedPdpl.addMinorCreditorId(scenario.minorCreditor().getCreditorAccountId());
            assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(expectedPdpl);
        }
    }

    private CreditorDocumentScenario persistScenario(boolean organisation) {
        return persistScenario(organisation, false);
    }

    private CreditorDocumentScenario persistScenario(boolean organisation, boolean missingWelshTitles) {
        EntityManagerTestDataPersistence persistence = new EntityManagerTestDataPersistence(entityManager);
        TestData data = new TestData(persistence);
        CreditorDocumentScenario scenario = CreditorDocumentScenario.create(data, organisation, missingWelshTitles);
        persistence.flushAndClear();
        return scenario;
    }

    private void persistDocumentHeader(BusinessUnitEntity businessUnit) {
        EntityManagerTestDataPersistence persistence = new EntityManagerTestDataPersistence(entityManager);
        TestData data = new TestData(persistence);
        data.save(DocumentHeaderTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId())
            .nameEn("Header Test Unit")
            .nameCy("Uned Prawf Pennawd")
            .addressEn(new DocumentHeaderAddress("English line 1", "English line 2", "English line 3",
                "English line 4", "English line 5"))
            .addressCy(new DocumentHeaderAddress("Welsh line 1", "Welsh line 2", "Welsh line 3",
                "Welsh line 4", "Welsh line 5"))
            .emailAddress("header-test@example.invalid")
            .build());
        persistence.flushAndClear();
    }

    private Header expectedHeader() {
        return Header.builder()
            .unitName(new LocalisedText("Header Test Unit", "Uned Prawf Pennawd"))
            .unitAddressLine1(new LocalisedText("English line 1", "Welsh line 1"))
            .unitAddressLine2(new LocalisedText("English line 2", "Welsh line 2"))
            .unitAddressLine3(new LocalisedText("English line 3", "Welsh line 3"))
            .unitAddressLine4(new LocalisedText("English line 4", "Welsh line 4"))
            .unitAddressLine5(new LocalisedText("English line 5", "Welsh line 5"))
            .unitPostcode("TE1 1ST")
            .unitTelephoneNumber1("01632 960001")
            .unitTelephoneNumber2("01632 960002")
            .unitEmail("header-test@example.invalid")
            .build();
    }

    private DocumentImposition expectedMinorCreditorImposition() {
        return DocumentImposition.builder()
            .date(LocalDateTime.of(2026, 4, 16, 10, 30))
            .type(new LocalisedText("Imposition Graph Result", "Welsh result title"))
            .amount(new BigDecimal("-80.00"))
            .paid(new BigDecimal("30.00"))
            .balance(new BigDecimal("-50.00"))
            .offenceNumber("DOC-OFF")
            .offenceTitle(new LocalisedText("Stored offence title", "Stored offence title"))
            .creditor(DocumentImposition.Creditor.builder()
                .name("Ms Creditor Minor")
                .accountNumber("IG551007")
                .address(Address.builder()
                    .line1("4 Minor Street")
                    .line2("Minor line 2")
                    .line3("Minor line 3")
                    .line4("Minor line 4")
                    .line5("Minor line 5")
                    .postcode("TE1 1ST").build())
                .bankSortCode("112244")
                .bankAccountNumber("12345679")
                .bankAccountReference("IG-REF-02")
                .build())
            .build();
    }

    private Debtor expectedGuardianDebtor() {
        return expectedDefendantDebtor()
            .name(Debtor.Name.builder()
                .title("Dr")
                .forenames("Test")
                .surname("Guardian").build())
            .address(address("Guardian", "TE3 3ST"))
            .birthDate(LocalDate.of(1970, 6, 7))
            .niNumber("ZZ000001Z")
            .telephoneHome("01632 960003")
            .telephoneBusiness("01632 960004")
            .telephoneMobile("07700 900002")
            .email1("guardian@example.invalid")
            .email2("guardian2@example.invalid")
            .aliasName1(null)
            .aliasName2("Guardian Alias")
            .aliasName3(null)
            .aliasName4(null)
            .aliasName5(null)
            .defendant(Debtor.Defendant.builder()
                .name(Debtor.DefendantName.builder()
                    .title("Mr")
                    .forenames("Test")
                    .surname("Defendant").build())
                .birthDate(LocalDate.of(2010, 4, 5)).isDebtor(false).build())
            .build();
    }

    private Debtor.DebtorBuilder expectedDefendantDebtor() {
        return Debtor.builder()
            .isOrganisation(false)
            .name(Debtor.Name.builder()
                .title("Ms")
                .forenames("Test")
                .surname("Debtor").build())
            .address(address("Debtor", "TE1 1ST"))
            .birthDate(LocalDate.of(1980, 2, 3))
            .niNumber("ZZ000000Z")
            .employer(Debtor.Employer.builder()
                .name("Test Employer")
                .address(address("Employer", "TE4 4ST"))
                .employeeNumber("TEST-EMP").build())
            .telephoneHome("01632 960001")
            .telephoneBusiness("01632 960002")
            .telephoneMobile("07700 900001")
            .email1("debtor@example.invalid")
            .email2("other@example.invalid")
            .vehicleMake("Test make")
            .vehicleRegistration("TEST-REG")
            .aliasName1("Alias One")
            .aliasName2("Alias Two")
            .aliasName3("Alias Three")
            .aliasName4("Alias Four")
            .aliasName5("Alias Five")
            .defendant(Debtor.Defendant.builder()
                .name(Debtor.DefendantName.builder()
                    .title("Ms")
                    .forenames("Test")
                    .surname("Debtor").build())
                .birthDate(LocalDate.of(1980, 2, 3))
                .isDebtor(true).build());
    }

    private Address address(String prefix, String postcode) {
        return Address.builder()
            .line1(prefix + " line 1").line2(prefix + " line 2").line3(prefix + " line 3")
            .line4(prefix + " line 4").line5(prefix + " line 5").postcode(postcode).build();
    }

    private Account expectedAccount(short businessUnitId, String accountNumber, BigDecimal amountImposed,
        BigDecimal amountPaid, BigDecimal balance) {
        return Account.builder()
            .buName("Graph Test Business Unit")
            .buId(businessUnitId)
            .buCode("GT")
            .accountNumber(accountNumber)
            .amountImposed(amountImposed)
            .amountPaid(amountPaid)
            .balance(balance)
            .build();
    }

    private DocumentInstanceEntity.DocumentInstanceEntityBuilder creditorDocumentInstance(DocumentElement... elements) {
        return DocumentInstanceTestData.builder()
            .associatedRecordId(null)
            .document(DocumentTestData.builder()
                .documentElements(List.of(elements))
                .build());
    }

    private void assertOnlyElementPopulated(GeneratedDocumentData result, DocumentElement element,
        PDPLInformation expectedPdplInformation) {
        DocumentData documentData = result.getDocumentData();
        if (element != DocumentElement.HEADER) {
            assertThat(documentData.getHeader()).isNull();
        }
        if (element != DocumentElement.DOCUMENT) {
            assertThat(documentData.getDocument()).isNull();
        }
        if (element != DocumentElement.ACCOUNT) {
            assertThat(documentData.getAccount()).isNull();
        }
        if (element != DocumentElement.DEBTOR) {
            assertThat(documentData.getDebtor()).isNull();
        }
        if (element != DocumentElement.DEFENDANT) {
            assertThat(documentData.getDefendant()).isNull();
        }
        if (element != DocumentElement.IMPOSITIONS) {
            assertThat(documentData.getImpositions()).isEmpty();
        }
        assertThat(result.getPdplInformation()).usingRecursiveComparison().isEqualTo(expectedPdplInformation);
    }
}
