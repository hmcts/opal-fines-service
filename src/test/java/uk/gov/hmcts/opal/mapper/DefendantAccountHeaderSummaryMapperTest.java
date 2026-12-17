package uk.gov.hmcts.opal.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountHeaderViewEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountStatus;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.OriginatorType;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon.AccountStatusCodeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.AccountTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.DebtorTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.OriginatorTypeEnum;
import uk.gov.hmcts.opal.mapper.DefendantAccountHeaderSummaryMapper.WriteOffFeature;

class DefendantAccountHeaderSummaryMapperTest extends AbstractMapperTest {

    private static final WriteOffFeature WRITE_OFF_DISABLED = new WriteOffFeature(false);

    @Autowired
    private DefendantAccountHeaderSummaryMapper mapper;

    @ParameterizedTest
    @CsvSource(value = {
        "true, true, Y", "true, false, N", "true, null, N",
        "false, true, N", "false, false, N", "false, null, N"
    }, nullValues = "null")
    void toDto_mapsWelshSpeaking(boolean enabled, Boolean welshLanguage, String expected) {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .accountNumber("177A")
            .businessUnitId((short) 78)
            .businessUnitName("N E Region")
            .businessUnitCode("NE")
            .welshLanguage(welshLanguage)
            .version(12L)
            .build();

        DefendantAccountHeaderSummary result = mapper.toDto(entity, WRITE_OFF_DISABLED, enabled);

        assertEquals(expected, result.getResponse().getBusinessUnitSummary().getWelshSpeaking());
        assertEquals((short) 78, result.getResponse().getBusinessUnitSummary().getBusinessUnitId());
        assertEquals("N E Region", result.getResponse().getBusinessUnitSummary().getBusinessUnitName());
        assertEquals("NE", result.getResponse().getBusinessUnitSummary().getBusinessUnitCode());
        assertEquals("177A", result.getResponse().getAccountNumber());
        assertEquals(12L, result.getVersion().longValue());
    }

    @ParameterizedTest
    @CsvSource(value = {"true, true", "false, false", "NULL, false"}, nullValues = "NULL")
    void mapToDto_returnsBooleanWhenWriteOffIsEnabled(Boolean storedEligibility, Boolean expectedEligibility) {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .allowWriteoffs(storedEligibility)
            .build();

        assertEquals(expectedEligibility,
            mapper.toDto(entity, new WriteOffFeature(true), false).getResponse().getAllowWriteoffs());
    }

    @Test
    void mapToDto_leavesWriteOffEligibilityUnsetWhenDisabled() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .allowWriteoffs(true)
            .build();

        assertNull(mapper.toDto(entity, WRITE_OFF_DISABLED, false).getResponse().getAllowWriteoffs());
    }

    @Test
    void mapToDto_setsParentGuardianDebtorTypeAndYouthFlag() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .debtorType(null)
            .hasParentGuardian(true)
            .birthDate(LocalDate.now().minusYears(15))
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        assertEquals(DebtorTypeEnum.PARENT_GUARDIAN, dto.getResponse().getDebtorType());
        assertTrue(dto.getResponse().getIsYouth());
    }

    @Test
    void mapToDto_setsDefaultDebtorTypeAndNotYouthWhenBirthDateMissing() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .debtorType(null)
            .hasParentGuardian(false)
            .birthDate(null)
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        assertEquals(DebtorTypeEnum.DEFENDANT, dto.getResponse().getDebtorType());
        assertFalse(dto.getResponse().getIsYouth());
    }

    @Test
    void mapToDto_setsHasConsolidatedAccountsReturnsTrue() {
        DefendantAccountHeaderViewEntity entity =
            DefendantAccountHeaderViewEntity.builder()
                .hasConsolidatedAccounts(true)
                .version(1L)
                .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        assertNotNull(dto);
        assertTrue(dto.getResponse().getHasConsolidatedAccounts());
    }

    @Test
    void mapToDto_setsHasConsolidatedAccountsReturnsFalse() {
        DefendantAccountHeaderViewEntity entity =
            DefendantAccountHeaderViewEntity.builder()
                .hasConsolidatedAccounts(false)
                .version(1L)
                .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        assertNotNull(dto);
        assertFalse(dto.getResponse().getHasConsolidatedAccounts());
    }

    @Test
    void testMapToDtoCoversFields() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .partyId(123L)
            .parentGuardianAccountPartyId(456L)
            .accountNumber("ACCT100")
            .accountType(DefendantAccountType.FINES)
            .originatorType(OriginatorType.TRANSFER_IN_ACCOUNT)
            .originatorName("Originator Name")
            .collectionOrder(Boolean.TRUE)
            .prosecutorCaseReference("PCR1")
            .fixedPenaltyTicketNumber("FPT1")
            .accountStatus(DefendantAccountStatus.LIVE)
            .businessUnitId((short) 77)
            .businessUnitName("BUName")
            .businessUnitCode("0046")
            .imposed(BigDecimal.valueOf(11))
            .arrears(BigDecimal.valueOf(22))
            .paid(BigDecimal.valueOf(33))
            .accountBalance(BigDecimal.valueOf(44))
            .organisation(false)
            .organisationName("MyOrg")
            .title("Mr")
            .firstnames("Robo")
            .surname("Cop")
            .birthDate(LocalDate.now().minusYears(10))
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        assertEquals("ACCT100", dto.getResponse().getAccountNumber());
        assertEquals("0046", dto.getResponse().getBusinessUnitSummary().getBusinessUnitCode());
        assertEquals(OriginatorTypeEnum.TFO, dto.getResponse().getOriginatorType());
        assertEquals("Originator Name", dto.getResponse().getOriginatorName());
        assertTrue(dto.getResponse().getCollectionOrder());
        assertNotNull(dto.getResponse().getPartyDetails());
    }

    @Test
    void mapToDto_mapsOriginatorTypes() {
        DefendantAccountHeaderViewEntity newEntity = DefendantAccountHeaderViewEntity.builder()
            .originatorType(OriginatorType.MAC_NEW_ACCOUNT)
            .version(1L)
            .build();
        DefendantAccountHeaderViewEntity tfoEntity = DefendantAccountHeaderViewEntity.builder()
            .originatorType(OriginatorType.TRANSFER_IN_ACCOUNT)
            .version(1L)
            .build();
        DefendantAccountHeaderViewEntity fpEntity = DefendantAccountHeaderViewEntity.builder()
            .originatorType(OriginatorType.FIXED_PENALTY)
            .version(1L)
            .build();

        assertEquals(OriginatorTypeEnum.NEW,
            mapper.toDto(newEntity, WRITE_OFF_DISABLED, false).getResponse().getOriginatorType());
        assertEquals(OriginatorTypeEnum.TFO,
            mapper.toDto(tfoEntity, WRITE_OFF_DISABLED, false).getResponse().getOriginatorType());
        assertEquals(OriginatorTypeEnum.FP,
            mapper.toDto(fpEntity, WRITE_OFF_DISABLED, false).getResponse().getOriginatorType());
    }

    @Test
    void mapToDto_preservesNullOriginatorFieldsAndCollectionOrder() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .originatorType(null)
            .originatorName(null)
            .collectionOrder(null)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertNull(dto.getResponse().getOriginatorType());
        assertNull(dto.getResponse().getOriginatorName());
        assertNull(dto.getResponse().getCollectionOrder());
    }

    @Test
    void testMapToDto_DefendantPartyId_ComesFromDefendantAccountPartyId() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .partyId(999L)
            .accountNumber("177A")
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertNotNull(dto);
        assertEquals("77", dto.getResponse().getDefendantAccountPartyId());
        assertNotEquals("999", dto.getResponse().getDefendantAccountPartyId());
    }

    @Test
    void testMapToDto_DefendantPartyId_NullWhenDefendantAccountPartyIdIsNull() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(88L)
            .defendantAccountPartyId(null)
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertNull(dto.getResponse().getDefendantAccountPartyId());
    }

    @Test
    void testMapToDto_NormalisesAccountTypeAndStatusDisplayName() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .accountNumber("177A")
            .accountType(DefendantAccountType.FINES)
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertEquals(AccountTypeEnum.FINE, dto.getResponse().getAccountType());
        assertEquals("Live", dto.getResponse().getAccountStatusReference().getAccountStatusDisplayName());
    }

    @Test
    void given_account_status_cs_when_mapping_then_status_code_and_display_name_are_correct() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .accountStatus(DefendantAccountStatus.ACCOUNT_CONSOLIDATED)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertEquals(AccountStatusCodeEnum.CS, dto.getResponse().getAccountStatusReference().getAccountStatusCode());
        assertEquals("Account consolidated",
            dto.getResponse().getAccountStatusReference().getAccountStatusDisplayName());
    }

    @Test
    void given_parent_guardian_party_id_when_mapping_then_parent_guardian_party_id_is_stringified() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .parentGuardianAccountPartyId(88L)
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertEquals("88", dto.getResponse().getParentGuardianPartyId());
    }

    @Test
    void given_null_account_type_when_mapping_then_account_type_is_null() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .accountType(null)
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertNull(dto.getResponse().getAccountType());
    }

    @Test
    void given_null_payment_amounts_when_mapping_then_payment_state_amounts_are_zero() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .accountStatus(DefendantAccountStatus.LIVE)
            .imposed(null)
            .arrears(null)
            .paid(null)
            .accountBalance(null)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertEquals(BigDecimal.ZERO, dto.getResponse().getPaymentStateSummary().getImposedAmount());
        assertEquals(BigDecimal.ZERO, dto.getResponse().getPaymentStateSummary().getArrearsAmount());
        assertEquals(BigDecimal.ZERO, dto.getResponse().getPaymentStateSummary().getPaidAmount());
        assertEquals(BigDecimal.ZERO, dto.getResponse().getPaymentStateSummary().getAccountBalance());
    }

    @Test
    void given_organisation_party_when_mapping_then_organisation_details_are_populated() {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .partyId(101L)
            .organisation(true)
            .organisationName("Acme Ltd")
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);

        assertTrue(dto.getResponse().getPartyDetails().getOrganisationFlag());
        assertEquals("101", dto.getResponse().getPartyDetails().getPartyId());
        assertEquals("Acme Ltd", dto.getResponse().getPartyDetails().getOrganisationDetails().getOrganisationName());
        assertNull(dto.getResponse().getPartyDetails().getIndividualDetails());
    }

    @Test
    void testMapToDto_SerialisedStructureMatchesApiFields() throws Exception {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .defendantAccountPartyId(77L)
            .partyId(77L)
            .accountNumber("177A")
            .organisation(false)
            .firstnames("Anna")
            .surname("Graham")
            .accountStatus(DefendantAccountStatus.LIVE)
            .version(1L)
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(entity, WRITE_OFF_DISABLED, false);
        String json = new ObjectMapper().writeValueAsString(dto);

        assertTrue(json.contains("\"defendant_account_party_id\""));
        assertTrue(json.contains("\"party_details\""));
        assertTrue(json.contains("\"account_number\""));
    }

    @Test
    void toDto_shouldCalculateBalanceCorrectlyWhenImposedAmountIsNegative() {
        DefendantAccountHeaderViewEntity accountHeaderView =
            DefendantAccountHeaderViewEntity.builder()
                .imposed(new BigDecimal("-50.00"))
                .paid(new BigDecimal("10.00"))
                .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(accountHeaderView, WRITE_OFF_DISABLED, false);
        assertEquals(new BigDecimal("-40.00"), dto.getResponse().getPaymentStateSummary().getAccountBalance());
    }

    @Test
    void toDto_shouldCalculateBalanceCorrectlyWhenImposedAmountIsPositive() {
        DefendantAccountHeaderViewEntity accountHeaderView = DefendantAccountHeaderViewEntity.builder()
            .imposed(new BigDecimal("50.00"))
            .paid(new BigDecimal("10"))
            .build();

        DefendantAccountHeaderSummary dto = mapper.toDto(accountHeaderView, WRITE_OFF_DISABLED, false);
        assertEquals(new BigDecimal("40.00"), dto.getResponse().getPaymentStateSummary().getAccountBalance());
    }
}
