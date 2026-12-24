package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Address;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.LocalisedText;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.CreditorAccountTestData;
import uk.gov.hmcts.opal.testdata.ImpositionTestData;
import uk.gov.hmcts.opal.testdata.MajorCreditorTestData;
import uk.gov.hmcts.opal.testdata.OffenceLegacyTestData;
import uk.gov.hmcts.opal.testdata.PartyTestData;
import uk.gov.hmcts.opal.testdata.ResultLegacyTestData;

class DocumentImpositionMapperTest {

    private final DocumentImpositionMapper mapper = Mappers.getMapper(DocumentImpositionMapper.class);
    private ImpositionEntity source;
    private CreditorAccountEntity creditor;
    private PDPLInformation pdpl;

    @BeforeEach
    void setUp() {
        creditor = CreditorAccountTestData.builder()
            .accountNumber("00000123")
            .businessUnit(BusinessUnitTestData.builder().accountNumberSuffix("AB").build())
            .minorCreditorParty(PartyTestData.builder()
                .build())
            .build();
        source = ImpositionTestData.builder()
            .creditorAccount(creditor)
            .result(ResultLegacyTestData.builder()
                .build())
            .build();
        pdpl = new PDPLInformation();
    }

    @Test
    void toImposition_mapsStoredOffenceMinorCreditorAndPdpl() {
        DocumentImposition mapped = mapper.toImposition(source, pdpl);

        assertThat(mapped).isEqualTo(DocumentImposition.builder()
            .date(LocalDateTime.of(2026, 4, 16, 9, 30, 45))
            .type(new LocalisedText("English result", "Welsh result"))
            .amount(new BigDecimal("-100.00"))
            .paid(new BigDecimal("25.00"))
            .balance(new BigDecimal("-75.00"))
            .offenceNumber("STORED")
            .offenceTitle(new LocalisedText("Stored offence", "Stored offence"))
            .creditor(expectedCreditor("Ms Test Creditor"))
            .build());
        PDPLInformation expected = new PDPLInformation();
        expected.addMinorCreditorId(123L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void toImposition_mapsMajorCreditorWithoutAddingPersonalData() {
        creditor.setCreditorAccountType(CreditorAccountType.MJ);
        creditor.setMajorCreditorOpal(MajorCreditorTestData.builder()
            .build());

        assertThat(mapper.toImposition(source, pdpl).getCreditor()).isEqualTo(expectedCreditor("Test Major Creditor"));
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(new PDPLInformation());
    }

    @Test
    void toImposition_leavesMajorCreditorAccountNumberSuffixEmptyWhenBusinessUnitIsAbsent() {
        creditor.setCreditorAccountType(CreditorAccountType.MJ);
        creditor.setMajorCreditorOpal(MajorCreditorTestData.builder().build());
        creditor.setBusinessUnit(null);

        DocumentImposition.Creditor expected = expectedCreditor("Test Major Creditor");
        expected.setAccountNumberSuffix(null);
        assertThat(mapper.toImposition(source, pdpl).getCreditor()).isEqualTo(expected);
    }

    @Test
    void toImposition_usesMinorCreditorOrganisationName() {
        creditor.getMinorCreditorParty().setOrganisation(true);
        creditor.getMinorCreditorParty().setOrganisationName("Test Creditor Organisation");

        assertThat(mapper.toImposition(source, pdpl).getCreditor())
            .isEqualTo(expectedCreditor("Test Creditor Organisation"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "Welsh offence")
    void toImposition_usesLinkedOffenceAndDefaultsMissingWelshTitle(String welshTitle) {
        source.setOffenceId(789L);
        source.setOffence(OffenceLegacyTestData.builder()
            .offenceTitleCy(welshTitle)
            .build());

        DocumentImposition mapped = mapper.toImposition(source, pdpl);

        assertThat(mapped.getOffenceNumber()).isEqualTo("LINKED");
        assertThat(mapped.getOffenceTitle())
            .isEqualTo(new LocalisedText("English offence", welshTitle == null ? "English offence" : welshTitle));
    }

    @Test
    void toImposition_defaultsMissingWelshResultTitleToEnglish() {
        source.getResult().setResultTitleCy(null);

        assertThat(mapper.toImposition(source, pdpl).getType())
            .isEqualTo(new LocalisedText("English result", "English result"));
    }

    @Test
    void toImposition_leavesTypeEmptyWhenResultIsAbsent() {
        source.setResult(null);

        assertThat(mapper.toImposition(source, pdpl).getType()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"-100, , -100, 0, -100", ", 25, 0, 25, 25", ", , 0, 0, 0", "-100, 100, -100, 100, 0"})
    void toImposition_defaultsMissingAmountsToZero(BigDecimal imposed, BigDecimal paid, BigDecimal expectedImposed,
        BigDecimal expectedPaid, BigDecimal balance) {
        source.setImposedAmount(imposed);
        source.setPaidAmount(paid);

        DocumentImposition mapped = mapper.toImposition(source, pdpl);

        assertThat(mapped.getAmount()).isEqualByComparingTo(expectedImposed);
        assertThat(mapped.getPaid()).isEqualByComparingTo(expectedPaid);
        assertThat(mapped.getBalance()).isEqualByComparingTo(balance);
    }

    @Test
    void toImposition_accumulatesPdplWithoutLosingExistingEntriesOrAddingDuplicates() {
        pdpl.addDefendantAccountId(321L);
        pdpl.addParentGuardianPartyId(654L);
        pdpl.addMinorCreditorId(987L);

        mapper.toImposition(source, pdpl);
        mapper.toImposition(source, pdpl);

        PDPLInformation expected = new PDPLInformation();
        expected.addDefendantAccountId(321L);
        expected.addParentGuardianPartyId(654L);
        expected.addMinorCreditorId(987L);
        expected.addMinorCreditorId(123L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    private DocumentImposition.Creditor expectedCreditor(String name) {
        return DocumentImposition.Creditor.builder()
            .name(name)
            .accountNumber("00000123")
            .accountNumberSuffix("AB")
            .address(Address.builder()
                .line1("Line 1")
                .line2("Line 2")
                .line3("Line 3")
                .line4("Line 4")
                .line5("Line 5")
                .postcode("TE1 1ST")
                .build())
            .bankSortCode("000000")
            .bankAccountNumber("00000000")
            .bankAccountReference("TEST-REF")
            .build();
    }
}
