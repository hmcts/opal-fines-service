package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Address;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.AliasEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;

class DocumentDebtorMapperTest {

    private final DocumentDebtorMapper mapper = Mappers.getMapper(DocumentDebtorMapper.class);
    private DefendantAccountEntity account;
    private PartyEntity debtor;
    private PartyEntity defendant;
    private DebtorDetailEntity detail;
    private PDPLInformation pdpl;

    @BeforeEach
    void setUp() {
        account = DefendantAccountEntity.builder()
            .defendantAccountId(123L)
            .build();
        debtor = PartyEntity.builder()
            .partyId(456L)
            .title("Dr")
            .forenames("Test")
            .surname("Guardian")
            .birthDate(LocalDate.of(1980, 2, 3))
            .niNumber("ZZ000000Z")
            .addressLine1("Debtor 1")
            .addressLine2("Debtor 2")
            .addressLine3("Debtor 3")
            .addressLine4("Debtor 4")
            .addressLine5("Debtor 5")
            .postcode("TE1 1ST")
            .homeTelephoneNumber("01632 960001")
            .workTelephoneNumber("01632 960002")
            .mobileTelephoneNumber("07700 900001")
            .primaryEmailAddress("debtor@example.invalid")
            .secondaryEmailAddress("other@example.invalid")
            .aliasEntities(List.of())
            .build();
        defendant = PartyEntity.builder()
            .partyId(789L)
            .title("Mr")
            .forenames("Test")
            .surname("Defendant")
            .birthDate(LocalDate.of(2010, 4, 5))
            .addressLine1("Must not use defendant address")
            .build();
        detail = DebtorDetailEntity.builder()
            .partyId(456L)
            .employerName("Test Employer")
            .employerAddressLine1("Employer 1")
            .employerAddressLine2("Employer 2")
            .employerAddressLine3("Employer 3")
            .employerAddressLine4("Employer 4")
            .employerAddressLine5("Employer 5")
            .employerPostcode("TE2 2ST")
            .employeeReference("TEST-EMP")
            .vehicleMake("Test make")
            .vehicleRegistration("TEST-REG")
            .build();
        pdpl = new PDPLInformation();
    }

    @Test
    void toDebtor_mapsGuardianDetailsAndSeparateDefendant() {
        Debtor mapped = map();

        assertThat(mapped).isEqualTo(Debtor.builder()
            .isOrganisation(false)
            .name(Debtor.Name.builder()
                .title("Dr")
                .forenames("Test")
                .surname("Guardian")
                .build())
            .address(address("Debtor", "TE1 1ST"))
            .birthDate(LocalDate.of(1980, 2, 3))
            .niNumber("ZZ000000Z")
            .employer(Debtor.Employer.builder()
                .name("Test Employer")
                .address(address("Employer", "TE2 2ST"))
                .employeeNumber("TEST-EMP")
                .build())
            .telephoneHome("01632 960001")
            .telephoneBusiness("01632 960002")
            .telephoneMobile("07700 900001")
            .email1("debtor@example.invalid")
            .email2("other@example.invalid")
            .vehicleMake("Test make")
            .vehicleRegistration("TEST-REG")
            .defendant(Debtor.Defendant.builder()
                .name(Debtor.DefendantName.builder()
                    .title("Mr")
                    .forenames("Test")
                    .surname("Defendant")
                    .build())
                .birthDate(LocalDate.of(2010, 4, 5))
                .isDebtor(false)
                .build())
            .build());
        PDPLInformation expected = new PDPLInformation();
        expected.addDefendantAccountId(123L);
        expected.addParentGuardianPartyId(456L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void toDebtor_identifiesDefendantAsDebtorByPartyIdRatherThanObjectIdentity() {
        defendant.setPartyId(456L);

        Debtor mapped = map();

        assertThat(mapped.getDefendant().isDebtor()).isTrue();
        assertThat(mapped.getDefendant().getName().getSurname()).isEqualTo("Defendant");
        assertThat(mapped.getName().getSurname()).isEqualTo("Guardian");
        PDPLInformation expected = new PDPLInformation();
        expected.addDefendantAccountId(123L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void toDebtor_mapsOrganisationWithoutLoggingItAsParentGuardian() {
        debtor.setOrganisation(true);
        debtor.setOrganisationName("Test Debtor Organisation");
        defendant.setOrganisation(true);
        defendant.setOrganisationName("Test Defendant Organisation");

        Debtor mapped = map();

        assertThat(mapped.isOrganisation()).isTrue();
        assertThat(mapped.getName().getOrganisationName()).isEqualTo("Test Debtor Organisation");
        assertThat(mapped.getDefendant().getOrganisationName()).isEqualTo("Test Defendant Organisation");
        assertThat(mapped.getDefendant().isDebtor()).isFalse();
        PDPLInformation expected = new PDPLInformation();
        expected.addDefendantAccountId(123L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void toDebtor_mapsAliasSlotsBySequenceAndIgnoresMissingOrUnsupportedSequences() {
        debtor.setAliasEntities(List.of(alias(5, "Five"), alias(2, "Two"), alias(4, "Four"),
            alias(1, "One"), alias(3, "Three"), alias(null, "Missing"), alias(0, "Zero"), alias(6, "Six")));

        Debtor mapped = map();

        assertThat(mapped.getAliasName1()).isEqualTo("Alias One");
        assertThat(mapped.getAliasName2()).isEqualTo("Alias Two");
        assertThat(mapped.getAliasName3()).isEqualTo("Alias Three");
        assertThat(mapped.getAliasName4()).isEqualTo("Alias Four");
        assertThat(mapped.getAliasName5()).isEqualTo("Alias Five");
    }

    @Test
    void toDebtor_mapsOrganisationAliasAndLeavesUnusedSlotsEmpty() {
        debtor.setAliasEntities(List.of(AliasEntity.builder()
            .sequenceNumber(2)
            .organisationName("Test Organisation Alias")
            .forenames("Ignored")
            .surname("Ignored")
            .build()));

        Debtor mapped = map();

        assertThat(mapped.getAliasName1()).isNull();
        assertThat(mapped.getAliasName2()).isEqualTo("Test Organisation Alias");
        assertThat(mapped.getAliasName3()).isNull();
        assertThat(mapped.getAliasName4()).isNull();
        assertThat(mapped.getAliasName5()).isNull();
    }

    @Test
    void toDebtor_preservesExistingPdplAndDoesNotDuplicateIds() {
        pdpl.addMinorCreditorId(987L);
        pdpl.addDefendantAccountId(654L);

        map();
        map();

        PDPLInformation expected = new PDPLInformation();
        expected.addMinorCreditorId(987L);
        expected.addDefendantAccountId(654L);
        expected.addDefendantAccountId(123L);
        expected.addParentGuardianPartyId(456L);
        assertThat(pdpl).usingRecursiveComparison().isEqualTo(expected);
    }

    private Debtor map() {
        return mapper.toDebtor(account, debtor, detail, defendant, pdpl);
    }

    private AliasEntity alias(Integer sequence, String surname) {
        return AliasEntity.builder()
            .sequenceNumber(sequence)
            .forenames("Alias")
            .surname(surname)
            .build();
    }

    private Address address(String prefix, String postcode) {
        return Address.builder()
            .line1(prefix + " 1")
            .line2(prefix + " 2")
            .line3(prefix + " 3")
            .line4(prefix + " 4")
            .line5(prefix + " 5")
            .postcode(postcode)
            .build();
    }
}
