package uk.gov.hmcts.opal.testdata;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitType;
import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountStatus;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountType;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorEntity;
import uk.gov.hmcts.opal.entity.offence.OffenceLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultType;

/**
 * Isolated creditor document graph saved in dependency order through the shared TestData persistence boundary.
 */
public record CreditorDocumentScenario(BusinessUnitEntity businessUnit, ImpositionEntity majorImposition,
                                       ImpositionEntity minorImposition,
                                       DefendantAccountEntity defendantAccount,
                                       DefendantAccountEntity guardianAccount, PartyEntity guardian,
                                       CreditorAccountEntity minorCreditor) {

    public static CreditorDocumentScenario create(TestData data, boolean organisation, boolean missingWelshTitles) {
        final BusinessUnitEntity businessUnit = data.save(BusinessUnitTestData.builder()
            .businessUnitName("Graph Test Business Unit").businessUnitCode("GT")
            .businessUnitType(BusinessUnitType.AREA).welshLanguage(false).build());
        final CourtLegacyEntity court = data.save(CourtLegacyTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId()).build());
        final ResultLegacyEntity result = data.save(ResultLegacyTestData.builder()
            .resultTitle("Imposition Graph Result").resultTitleCy(missingWelshTitles ? null : "Welsh result title")
            .resultType(ResultType.ACTION).active(true).imposition(true).impositionAccruing(false).build());
        final OffenceLegacyEntity offence = data.save(OffenceLegacyTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId()).cjsCode("IG5510").offenceTitle("Imposition Graph Offence")
            .offenceTitleCy(missingWelshTitles ? null : "Welsh offence title").build());
        final MajorCreditorEntity majorReference = data.save(MajorCreditorTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId()).majorCreditorCode("IGMC").name("Graph Major Creditor")
            .addressLine1("2 Creditor Road").addressLine2("Major line 2").addressLine3("Major line 3")
            .addressLine4("Major line 4").addressLine5("Major line 5").postcode("GT1 2MC").build());
        PartyEntity.PartyEntityBuilder debtorBuilder = organisation
            ? PartyTestData.organisationBuilder().organisationName("Test Debtor Organisation")
            : PartyTestData.builder().surname("Debtor").birthDate(LocalDate.of(1980, 2, 3)).niNumber("ZZ000000Z");
        final PartyEntity debtor = data.save(debtorBuilder.addressLine1("Debtor line 1")
            .addressLine2("Debtor line 2").addressLine3("Debtor line 3").addressLine4("Debtor line 4")
            .addressLine5("Debtor line 5").postcode("TE1 1ST").homeTelephoneNumber("01632 960001")
            .workTelephoneNumber("01632 960002").mobileTelephoneNumber("07700 900001")
            .primaryEmailAddress("debtor@example.invalid").secondaryEmailAddress("other@example.invalid").build());
        final PartyEntity defendant = data.save(PartyTestData.builder().title("Mr").forenames("Test")
            .surname("Defendant").birthDate(LocalDate.of(2010, 4, 5)).build());
        final PartyEntity guardian = data.save(PartyTestData.builder().title("Dr").forenames("Test")
            .surname("Guardian").birthDate(LocalDate.of(1970, 6, 7)).niNumber("ZZ000001Z")
            .addressLine1("Guardian line 1").addressLine2("Guardian line 2").addressLine3("Guardian line 3")
            .addressLine4("Guardian line 4").addressLine5("Guardian line 5").postcode("TE3 3ST")
            .homeTelephoneNumber("01632 960003").workTelephoneNumber("01632 960004")
            .mobileTelephoneNumber("07700 900002").primaryEmailAddress("guardian@example.invalid")
            .secondaryEmailAddress("guardian2@example.invalid").build());
        final DefendantAccountEntity first = account(data, businessUnit, "IG551002", "-250.00", "25.00", "-225.00");
        final DefendantAccountEntity second = account(data, businessUnit, "IG551008", "-80.00", "30.00", "-50.00");
        associate(data, first, debtor, AssociationType.DEFENDANT, true);
        associate(data, second, defendant, AssociationType.DEFENDANT, false);
        associate(data, second, guardian, AssociationType.PARENT_GUARDIAN, true);
        details(data, debtor);
        details(data, guardian);
        String[] names = {"Five", "Two", "Four", "One", "Three"};
        int[] slots = {5, 2, 4, 1, 3};
        for (int index = 0; index < slots.length; index++) {
            data.save(AliasTestData.builder().party(debtor).sequenceNumber(slots[index]).surname(names[index])
                .organisationName(organisation && slots[index] == 1 ? "Test Organisation Alias" : null).build());
        }
        data.save(AliasTestData.builder().party(guardian).sequenceNumber(2).forenames("Guardian").surname("Alias")
            .build());
        PartyEntity minorParty = data.save(PartyTestData.builder().forenames("Creditor").surname("Minor")
            .addressLine1("4 Minor Street").addressLine2("Minor line 2").addressLine3("Minor line 3")
            .addressLine4("Minor line 4").addressLine5("Minor line 5").build());
        CreditorAccountEntity major = data.save(CreditorAccountTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId())
            .accountNumber("IG551004").creditorAccountType(CreditorAccountType.MJ)
            .majorCreditorId(majorReference.getMajorCreditorId())
            .bankSortCode("112233").bankAccountNumber("12345678").bankAccountReference("IG-REF-01").build());
        CreditorAccountEntity minor = data.save(CreditorAccountTestData.builder()
            .businessUnitId(businessUnit.getBusinessUnitId())
            .accountNumber("IG551007").minorCreditorPartyId(minorParty.getPartyId())
            .bankSortCode("112244").bankAccountNumber("12345679").bankAccountReference("IG-REF-02").build());
        ImpositionEntity majorImposition = imposition(data, first, major, court, result, 9,
            "-250.00", "25.00", offence.getOffenceId(),
            "IGNORED", "Ignored stored offence title");
        ImpositionEntity minorImposition = imposition(data, second, minor, court, result, 10, "-80.00", "30.00", null,
            "DOC-OFF", "Stored offence title");
        return new CreditorDocumentScenario(
            businessUnit, majorImposition, minorImposition, first, second, guardian, minor);
    }

    public static DefendantAccountEntity account(TestData data, BusinessUnitEntity businessUnit, String number,
        String imposed, String paid, String balance) {
        return data.save(DefendantAccountTestData.builder().businessUnit(businessUnit).accountNumber(number)
            .amountImposed(new BigDecimal(imposed)).amountPaid(new BigDecimal(paid))
            .accountBalance(new BigDecimal(balance)).accountStatus(DefendantAccountStatus.LIVE)
            .accountType(DefendantAccountType.FINES).build());
    }

    public static void associate(TestData data, DefendantAccountEntity account, PartyEntity party,
        AssociationType type, boolean debtor) {
        data.save(DefendantAccountPartiesTestData.builder().defendantAccount(account).party(party)
            .associationType(type).debtor(debtor).build());
    }

    private static void details(TestData data, PartyEntity party) {
        data.save(DebtorDetailTestData.builder().partyId(party.getPartyId())
            .employerAddressLine1("Employer line 1").employerAddressLine2("Employer line 2")
            .employerAddressLine3("Employer line 3").employerAddressLine4("Employer line 4")
            .employerAddressLine5("Employer line 5").employerPostcode("TE4 4ST").build());
    }

    private static ImpositionEntity imposition(TestData data, DefendantAccountEntity account,
        CreditorAccountEntity creditor, CourtLegacyEntity court,
        ResultLegacyEntity result, int hour, String imposed,
        String paid, Long offence, String code, String title) {
        return data.save(ImpositionTestData.builder().defendantAccountId(account.getDefendantAccountId())
            .creditorAccountId(creditor.getCreditorAccountId()).imposingCourtId(court.getCourtId())
            .resultId(result.getResultId())
            .postedDate(LocalDateTime.of(2026, 4, 17, hour, 0)).imposedDate(LocalDateTime.of(2026, 4, 16, hour, 30))
            .imposedAmount(new BigDecimal(imposed)).paidAmount(new BigDecimal(paid))
            .offenceId(offence).offenceCode(code).offenceTitle(title).build());
    }
}
