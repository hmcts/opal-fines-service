package uk.gov.hmcts.opal.entity;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.ConsolidatedAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountStatus;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.OriginatorType;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefendantAccountEntityTest {

    @Test
    void testGettersAndSetters() {
        DefendantAccountEntity defendantAccount = new DefendantAccountEntity();
        final LocalDate now = LocalDate.now();

        // Set values using setters
        defendantAccount.setDefendantAccountId(1L);
        defendantAccount.setBusinessUnit(new BusinessUnitEntity());
        defendantAccount.setAccountNumber("123456");
        defendantAccount.setImposedHearingDate(now);
        defendantAccount.setImposingCourtId(1L);
        defendantAccount.setAmountImposed(BigDecimal.valueOf(1.1));
        defendantAccount.setAmountPaid(BigDecimal.valueOf(1.1));
        defendantAccount.setAccountBalance(BigDecimal.valueOf(1.1));
        defendantAccount.setAccountStatus(DefendantAccountStatus.LIVE);
        defendantAccount.setCompletedDate(now);
        defendantAccount.setEnforcingCourt(CourtLegacyEntity.builder().build());
        defendantAccount.setLastHearingCourt(CourtLegacyEntity.builder().build());
        defendantAccount.setLastHearingDate(now);
        defendantAccount.setLastMovementDate(now);
        defendantAccount.setLastEnforcement("123456");
        defendantAccount.setLastChangedDate(now);
        defendantAccount.setOriginatorName("name");
        defendantAccount.setOriginatorId("reference");
        defendantAccount.setOriginatorType(OriginatorType.MAC_NEW_ACCOUNT);
        defendantAccount.setAllowWriteoffs(true);
        defendantAccount.setAllowCheques(true);
        defendantAccount.setChequeClearancePeriod((short)1);
        defendantAccount.setCreditTransferClearancePeriod((short)1);
        defendantAccount.setEnforcementOverrideResultId("123456");
        defendantAccount.setEnforcementOverrideEnforcerCode((short) 1);
        defendantAccount.setEnforcementOverrideTfoLjaId((short)1);
        defendantAccount.setUnitFineDetail("detail");
        defendantAccount.setUnitFineValue(BigDecimal.valueOf(1.1));
        defendantAccount.setCollectionOrder(true);
        defendantAccount.setCollectionOrderEffectiveDate(now);
        defendantAccount.setFurtherStepsNoticeDate(now);
        defendantAccount.setConfiscationOrderDate(now);
        defendantAccount.setFineRegistrationDate(now);
        defendantAccount.setConsolidatedAccountType(ConsolidatedAccountType.MASTER);
        defendantAccount.setPaymentCardRequested(true);
        defendantAccount.setPaymentCardRequestedDate(now);
        defendantAccount.setPaymentCardRequestedBy("requested");
        defendantAccount.setProsecutorCaseReference("reference");
        defendantAccount.setEnforcementCaseStatus("status");
        defendantAccount.setAccountType(DefendantAccountType.FINES);


        // Test getters
        assertEquals(Long.valueOf(1L), defendantAccount.getDefendantAccountId());
        assertEquals(new BusinessUnitEntity(), defendantAccount.getBusinessUnit());
        assertEquals("123456", defendantAccount.getAccountNumber());
        assertEquals(now, defendantAccount.getImposedHearingDate());
        assertEquals(Long.valueOf(1L), defendantAccount.getImposingCourtId());
        assertEquals(new BigDecimal("1.1"), defendantAccount.getAmountImposed());
        assertEquals(new BigDecimal("1.1"), defendantAccount.getAmountPaid());
        assertEquals(new BigDecimal("1.1"), defendantAccount.getAccountBalance());
        assertEquals(DefendantAccountStatus.LIVE, defendantAccount.getAccountStatus());
        assertEquals(now, defendantAccount.getCompletedDate());
        assertEquals(CourtLegacyEntity.builder().build(), defendantAccount.getEnforcingCourt());
        assertEquals(CourtLegacyEntity.builder().build(), defendantAccount.getLastHearingCourt());
        assertEquals(now, defendantAccount.getLastHearingDate());
        assertEquals(now, defendantAccount.getLastMovementDate());
        assertEquals("123456", defendantAccount.getLastEnforcement());
        assertEquals(now, defendantAccount.getLastChangedDate());
        assertEquals("name", defendantAccount.getOriginatorName());
        assertEquals("reference", defendantAccount.getOriginatorId());
        assertEquals(OriginatorType.MAC_NEW_ACCOUNT, defendantAccount.getOriginatorType());
        assertTrue(defendantAccount.getAllowWriteoffs());
        assertTrue(defendantAccount.getAllowCheques());
        assertEquals(Short.valueOf((short) 1), defendantAccount.getChequeClearancePeriod());
        assertEquals(Short.valueOf((short) 1), defendantAccount.getCreditTransferClearancePeriod());
        assertEquals("123456", defendantAccount.getEnforcementOverrideResultId());
        assertEquals((short) 1, defendantAccount.getEnforcementOverrideEnforcerCode());
        assertEquals(Short.valueOf((short) 1), defendantAccount.getEnforcementOverrideTfoLjaId());
        assertEquals("detail", defendantAccount.getUnitFineDetail());
        assertEquals(new BigDecimal("1.1"), defendantAccount.getUnitFineValue());
        assertTrue(defendantAccount.getCollectionOrder());
        assertEquals(now, defendantAccount.getCollectionOrderEffectiveDate());
        assertEquals(now, defendantAccount.getFurtherStepsNoticeDate());
        assertEquals(now, defendantAccount.getConfiscationOrderDate());
        assertEquals(now, defendantAccount.getFineRegistrationDate());
        assertEquals(ConsolidatedAccountType.MASTER, defendantAccount.getConsolidatedAccountType());
        assertTrue(defendantAccount.getPaymentCardRequested());
        assertEquals(now, defendantAccount.getPaymentCardRequestedDate());
        assertEquals("requested", defendantAccount.getPaymentCardRequestedBy());
        assertEquals("reference", defendantAccount.getProsecutorCaseReference());
        assertEquals("status", defendantAccount.getEnforcementCaseStatus());
        assertEquals(DefendantAccountType.FINES, defendantAccount.getAccountType());

    }

    @Test
    void testLombokMethods() {
        DefendantAccountEntity defendantAccount1 = new DefendantAccountEntity();
        defendantAccount1.setDefendantAccountId(1L);

        DefendantAccountEntity defendantAccount2 = new DefendantAccountEntity();
        defendantAccount2.setDefendantAccountId(1L);

        DefendantAccountEntity differentDefendantAccount = new DefendantAccountEntity();
        differentDefendantAccount.setDefendantAccountId(2L);

        // Test equals method
        assertEquals(defendantAccount1, defendantAccount2);
        assertNotEquals(defendantAccount1, differentDefendantAccount);

        // Test hashCode method
        assertEquals(defendantAccount1.hashCode(), defendantAccount2.hashCode());
        assertNotEquals(defendantAccount1.hashCode(), differentDefendantAccount.hashCode());

        // Test toString method
        assertNotNull(defendantAccount1.toString());
    }

    @Test
    void isInBusinessUnit_returnsTrueWhenBusinessUnitMatches() {
        DefendantAccountEntity defendantAccount = DefendantAccountEntity.builder()
            .businessUnit(BusinessUnitEntity.builder().businessUnitId((short) 78).build())
            .build();

        assertTrue(defendantAccount.isInBusinessUnit("78"));
    }

    @Test
    void isInBusinessUnit_returnsFalseWhenBusinessUnitDoesNotMatch() {
        DefendantAccountEntity defendantAccount = DefendantAccountEntity.builder()
            .businessUnit(BusinessUnitEntity.builder().businessUnitId((short) 77).build())
            .build();

        assertFalse(defendantAccount.isInBusinessUnit("78"));
    }

    @Test
    void isInBusinessUnit_returnsFalseWhenBusinessUnitIsMissing() {
        DefendantAccountEntity defendantAccount = DefendantAccountEntity.builder()
            .businessUnit(null)
            .build();

        assertFalse(defendantAccount.isInBusinessUnit("78"));
    }
}
