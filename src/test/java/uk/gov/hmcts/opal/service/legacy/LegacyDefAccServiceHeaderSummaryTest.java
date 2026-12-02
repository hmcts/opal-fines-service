package uk.gov.hmcts.opal.service.legacy;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountService.GET_HEADER_SUMMARY;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.dto.common.PaymentStateSummary;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon.AccountStatusCodeEnum;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryCommon;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.AccountTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.DebtorTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.OriginatorTypeEnum;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentStateSummaryCommon;

class LegacyDefAccServiceHeaderSummaryTest extends AbstractLegacyDefAccServiceTest {

    @Test
    void testGetHeaderSummary_omitsWriteOffEligibilityWithoutCheckingFeatureFlags() {
        BigInteger rawVersion = new BigInteger("9223372036854775808");
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();
        responseBody.setVersion(rawVersion);
        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary actual = legacyDefendantAccountService.getHeaderSummary(1L);

        assertNull(actual.getResponse().getAllowWriteoffs());
        assertEquals(rawVersion, actual.getVersion());
        verifyNoInteractions(featureToggleApi);
    }

    @Test
    void testGetHeaderSummary_success() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary actual = legacyDefendantAccountService.getHeaderSummary(1L);

        final GetDefendantAccountHeaderSummary200Response expected =
            GetDefendantAccountHeaderSummary200Response.builder()
            .defendantAccountId("1")
            .debtorType(DebtorTypeEnum.DEFENDANT)
            .isYouth(false)
            .accountNumber("SAMPLE")
            .accountType(AccountTypeEnum.FINE)
            .accountStatusReference(AccountStatusReferenceCommon.builder()
                                        .accountStatusCode(AccountStatusCodeEnum.L)
                                        .accountStatusDisplayName(null)
                                        .build())
            .businessUnitSummary(BusinessUnitSummaryCommon.builder()
                                     .businessUnitId((short) 1)
                                     .businessUnitName("Test BU")
                                     .businessUnitCode("0046")
                                     .welshSpeaking("N")
                                     .build())
            .paymentStateSummary(PaymentStateSummaryCommon.builder()
                                     .imposedAmount(BigDecimal.ZERO)
                                     .arrearsAmount(BigDecimal.ZERO)
                                     .paidAmount(BigDecimal.ZERO)
                                     .accountBalance(BigDecimal.ZERO)
                                     .build())
            .partyDetails(PartyDetailsCommon.builder()
                              .partyId("1")
                              .organisationFlag(false)
                              .organisationDetails(null)
                              .individualDetails(null)
                              .build())
            .originatorType(OriginatorTypeEnum.NEW)
            .originatorName("Originator Name")
            .collectionOrder(Boolean.TRUE)
            .build();

        assertNotNull(actual, "Expected non-null header summary");
        assertEquals(expected.getDefendantAccountId(), actual.getResponse().getDefendantAccountId());
        assertEquals(expected.getDebtorType(), actual.getResponse().getDebtorType());
        assertEquals(expected.getIsYouth(), actual.getResponse().getIsYouth());
        assertEquals(expected.getAccountNumber(), actual.getResponse().getAccountNumber());
        assertEquals(expected.getAccountStatusReference().getAccountStatusCode(),
            actual.getResponse().getAccountStatusReference().getAccountStatusCode());
        assertEquals(expected.getBusinessUnitSummary().getBusinessUnitName(),
            actual.getResponse().getBusinessUnitSummary().getBusinessUnitName());
        assertEquals(expected.getBusinessUnitSummary().getBusinessUnitCode(),
            actual.getResponse().getBusinessUnitSummary().getBusinessUnitCode());
        assertEquals(expected.getPaymentStateSummary().getImposedAmount(),
            actual.getResponse().getPaymentStateSummary().getImposedAmount());
        assertEquals(expected.getOriginatorType(), actual.getResponse().getOriginatorType());
        assertEquals(expected.getOriginatorName(), actual.getResponse().getOriginatorName());
        assertEquals(expected.getCollectionOrder(), actual.getResponse().getCollectionOrder());
    }

    @Test
    void testGetHeaderSummary_nonZeroAmounts_andCustomBu() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody =
            LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                .version(BigInteger.ONE)
                .defendantAccountId("1")
                .accountNumber("SAMPLE")
                .accountType("Fine")
                .accountStatusReference(
                    uk.gov.hmcts.opal.dto.legacy.common.AccountStatusReference.builder()
                        .accountStatusCode("L")
                        .build()
                )
                .businessUnitSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary.builder()
                        .businessUnitId("78")
                        .businessUnitCode("BU78")
                        .businessUnitName("Test BU")
                        .welshSpeaking("N")
                        .build()
                )
                .paymentStateSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
                        .imposedAmount("700.58")
                        .arrearsAmount("0")
                        .paidAmount("200.00")
                        .accountBalance("500.58")
                        .build()
                )
                .partyDetails(
                    uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder()
                        .organisationFlag(false)
                        .build()
                )
                .build();

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);

        assertNotNull(published);
        assertEquals("SAMPLE", published.getResponse().getAccountNumber());
        assertEquals(AccountTypeEnum.FINE, published.getResponse().getAccountType());
        assertEquals(AccountStatusCodeEnum.L,
            published.getResponse().getAccountStatusReference().getAccountStatusCode());
        assertEquals("Live", published.getResponse().getAccountStatusReference().getAccountStatusDisplayName());
        assertEquals((short) 78, published.getResponse().getBusinessUnitSummary().getBusinessUnitId());
        assertEquals("BU78", published.getResponse().getBusinessUnitSummary().getBusinessUnitCode());
        assertEquals("Test BU", published.getResponse().getBusinessUnitSummary().getBusinessUnitName());
        assertEquals(new BigDecimal("700.58"), published.getResponse().getPaymentStateSummary().getImposedAmount());
        assertEquals(BigDecimal.ZERO, published.getResponse().getPaymentStateSummary().getArrearsAmount());
        assertEquals(new BigDecimal("200.00"), published.getResponse().getPaymentStateSummary().getPaidAmount());
        assertEquals(new BigDecimal("500.58"), published.getResponse().getPaymentStateSummary().getAccountBalance());
    }

    @Test
    void testGetHeaderSummary_resolvesBusinessUnitCodeFromBusinessUnitId() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody =
            LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                .version(BigInteger.ONE)
                .defendantAccountId("1")
                .accountNumber("SAMPLE")
                .accountType("Fine")
                .accountStatusReference(
                    uk.gov.hmcts.opal.dto.legacy.common.AccountStatusReference.builder()
                        .accountStatusCode("L")
                        .build()
                )
                .businessUnitSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary.builder()
                        .businessUnitId("78")
                        .businessUnitCode("78")
                        .businessUnitName("Test BU")
                        .welshSpeaking("N")
                        .build()
                )
                .paymentStateSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
                        .imposedAmount("0")
                        .arrearsAmount("0")
                        .paidAmount("0")
                        .accountBalance("0")
                        .build()
                )
                .partyDetails(
                    uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder()
                        .organisationFlag(false)
                        .build()
                )
                .build();

        when(businessUnitRepository.findById((short) 78)).thenReturn(
            Optional.of(BusinessUnitEntity.builder().businessUnitId((short) 78).businessUnitCode("NE").build())
        );
        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);

        assertEquals("NE", published.getResponse().getBusinessUnitSummary().getBusinessUnitCode());
    }

    @Test
    void testGetHeaderSummary_setsDefendantPartyIdCorrectly() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();
        responseBody.setDefendantPartyId("77");

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary result = legacyDefendantAccountService.getHeaderSummary(1L);

        assertNotNull(result);
        assertEquals("77", result.getResponse().getDefendantAccountPartyId());
    }

    @Test
    void testGetHeaderSummary_blankAmounts_defaultToZero() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody =
            LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                .defendantAccountId("1")
                .accountNumber("SAMPLE")
                .accountType("Fine")
                .accountStatusReference(
                    uk.gov.hmcts.opal.dto.legacy.common.AccountStatusReference.builder()
                        .accountStatusCode("L")
                        .accountStatusDisplayName("Live")
                        .build()
                )
                .businessUnitSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary.builder()
                        .businessUnitId("78")
                        .businessUnitCode("BU78")
                        .businessUnitName("Test BU")
                        .welshSpeaking("N")
                        .build()
                )
                .paymentStateSummary(
                    uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
                        .imposedAmount("")
                        .arrearsAmount(null)
                        .paidAmount("NaN")
                        .accountBalance("0")
                        .build()
                )
                .partyDetails(uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder().build())
                .build();

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);
        PaymentStateSummaryCommon paymentStateSummary = published.getResponse().getPaymentStateSummary();
        assertEquals(BigDecimal.ZERO, paymentStateSummary.getImposedAmount());
        assertEquals(BigDecimal.ZERO, paymentStateSummary.getArrearsAmount());
        assertEquals(BigDecimal.ZERO, paymentStateSummary.getPaidAmount());
        assertEquals(BigDecimal.ZERO, paymentStateSummary.getAccountBalance());
    }

    @Test
    void testGetHeaderSummary_gatewayThrows_hitsCatchAndRethrows() {
        doThrow(new RuntimeException("boom"))
            .when(gatewayService)
            .postToGateway(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

        assertThrows(RuntimeException.class, () -> legacyDefendantAccountService.getHeaderSummary(1L));
    }

    @Test
    void testGetHeaderSummary_withIndividualDetails_executesMappingBranches() {
        uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails legacyInd =
            uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.builder()
                .title("Mr")
                .forenames("John")
                .surname("Smith")
                .individualAliases(new uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.IndividualAlias[0])
                .build();

        uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails party =
            uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder()
                .individualDetails(legacyInd)
                .build();

        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();
        responseBody.setPartyDetails(party);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);

        assertEquals("SAMPLE", published.getResponse().getAccountNumber());
        assertEquals(AccountTypeEnum.FINE, published.getResponse().getAccountType());
    }

    @Test
    void testGetHeaderSummary_whenCommonSectionsNull_executesNullBranches() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody =
            LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                .defendantAccountId("1")
                .accountNumber("SAMPLE")
                .accountType("Fine")
                .partyDetails(uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder().build())
                .build();

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);

        assertEquals("SAMPLE", published.getResponse().getAccountNumber());
        assertEquals(AccountTypeEnum.FINE, published.getResponse().getAccountType());
        assertNull(published.getResponse().getAccountStatusReference());
        assertNull(published.getResponse().getBusinessUnitSummary());
        assertNull(published.getResponse().getPaymentStateSummary());
    }

    @Test
    void testGetHeaderSummary_withOrganisationDetails_executesMappingBranches() {
        uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails.OrganisationAlias[] orgAliasArr =
            new uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails.OrganisationAlias[] {
                uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails.OrganisationAlias.builder()
                    .aliasId("ORG1")
                    .sequenceNumber(Short.valueOf("1"))
                    .organisationName("AliasCo")
                    .build()
            };

        uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails legacyOrg =
            uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails.builder()
                .organisationName("MainCo")
                .organisationAliases(orgAliasArr)
                .build();

        uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails party =
            uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder()
                .organisationDetails(legacyOrg)
                .build();

        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();
        responseBody.setPartyDetails(party);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(responseBody.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary published = legacyDefendantAccountService.getHeaderSummary(1L);

        assertEquals("SAMPLE", published.getResponse().getAccountNumber());
        assertEquals(AccountTypeEnum.FINE, published.getResponse().getAccountType());
    }

    @Test
    void testGetHeaderSummary_legacyFailure5xx_logsAndThrowsHttpServerErrorException() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();

        mockGatewayResponse(GET_HEADER_SUMMARY,
            new ResponseEntity<>(responseBody.toXml(), HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> legacyDefendantAccountService.getHeaderSummary(1L))
            .isInstanceOf(HttpServerErrorException.class).hasMessage("503 Legacy gateway returned failure");
    }

    @Test
    void testGetHeaderSummary_exceptionBranch_rethrows() {
        LegacyGetDefendantAccountHeaderSummaryResponse responseBody = createHeaderSummaryResponse();

        when(gatewayClient.post(eq(GET_HEADER_SUMMARY), anyString(), any()))
            .thenThrow(new RuntimeException("boom"));

        assertThrows(RuntimeException.class, () -> legacyDefendantAccountService.getHeaderSummary(1L));
    }

    @Test
    void testGetHeaderSummary_numberInputs_mapToBigDecimal() {
        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        PaymentStateSummary pay = PaymentStateSummary.builder()
            .imposedAmount(new BigDecimal("100.0"))
            .arrearsAmount(BigDecimal.valueOf(0))
            .paidAmount(BigDecimal.valueOf(25L))
            .accountBalance(BigDecimal.valueOf(75.5f))
            .build();

        resp.setPaymentStateSummary(
            uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
                .imposedAmount(pay.getImposedAmount().toString())
                .arrearsAmount(pay.getArrearsAmount().toString())
                .paidAmount(pay.getPaidAmount().toString())
                .accountBalance(pay.getAccountBalance().toString())
                .build()
        );

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);

        PaymentStateSummaryCommon ps = out.getResponse().getPaymentStateSummary();
        assertEquals(0, ps.getImposedAmount().compareTo(new BigDecimal("100.0")));
        assertEquals(0, ps.getArrearsAmount().compareTo(new BigDecimal("0")));
        assertEquals(0, ps.getPaidAmount().compareTo(new BigDecimal("25")));
        assertEquals(0, ps.getAccountBalance().compareTo(new BigDecimal("75.5")));
    }

    @Test
    void testGetHeaderSummary_unsupportedPaymentType_defaultsZero() {
        uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary pay =
            uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
            .imposedAmount("0")
            .build();

        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        resp.setPaymentStateSummary(pay);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);
        assertEquals(BigDecimal.ZERO, out.getResponse().getPaymentStateSummary().getImposedAmount());
    }

    @Test
    void testGetHeaderSummary_individualAliases_areMapped() {
        uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.IndividualAlias alias =
            uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.IndividualAlias.builder()
            .aliasId("AL1")
            .sequenceNumber(Short.valueOf("1"))
            .surname("AliasSurname")
            .forenames("AliasForenames")
            .build();
        uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails ind =
            uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.builder()
            .title("Mr")
            .forenames("John")
            .surname("Smith")
            .individualAliases(new uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.IndividualAlias[] {alias})
            .build();

        uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails party =
            uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder()
            .individualDetails(ind)
            .build();

        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        resp.setPartyDetails(party);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);
        assertNotNull(out.getResponse().getPartyDetails().getIndividualDetails().getIndividualAliases());
        assertEquals(1, out.getResponse().getPartyDetails().getIndividualDetails().getIndividualAliases().size());
    }

    @Test
    void getHeaderSummary_returns_true_for_hasConsolidatedAccounts() {
        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        resp.setHasConsolidatedAccounts(Boolean.TRUE);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);
        assertTrue(out.getResponse().getHasConsolidatedAccounts());
    }

    @Test
    void getHeaderSummary_mapsLegacyWelshSpeakingTrueToY() {
        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        resp.getBusinessUnitSummary().setWelshSpeaking("true");

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);

        assertEquals("Y", out.getResponse().getBusinessUnitSummary().getWelshSpeaking());
    }

    @Test
    void getHeaderSummary_returns_false_for_hasConsolidatedAccounts() {
        LegacyGetDefendantAccountHeaderSummaryResponse resp = createHeaderSummaryResponse();
        resp.setHasConsolidatedAccounts(Boolean.FALSE);

        mockGatewayResponse(GET_HEADER_SUMMARY, new ResponseEntity<>(resp.toXml(), HttpStatus.OK));

        DefendantAccountHeaderSummary out = legacyDefendantAccountService.getHeaderSummary(1L);
        assertFalse(out.getResponse().getHasConsolidatedAccounts());
    }

    private LegacyGetDefendantAccountHeaderSummaryResponse createHeaderSummaryResponse() {
        return LegacyGetDefendantAccountHeaderSummaryResponse.builder()
            .defendantAccountId("1")
            .accountNumber("SAMPLE")
            .accountType("Fine")
            .accountStatusReference(
                uk.gov.hmcts.opal.dto.legacy.common.AccountStatusReference.builder()
                    .accountStatusCode("L")
                    .accountStatusDisplayName("Live")
                    .build()
            )
            .businessUnitSummary(
                uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary.builder()
                    .businessUnitId("1")
                    .businessUnitCode("BU01")
                    .businessUnitName("Test BU")
                    .businessUnitCode("0046")
                    .welshSpeaking("N")
                    .build()
            )
            .paymentStateSummary(
                uk.gov.hmcts.opal.dto.legacy.common.PaymentStateSummary.builder()
                    .imposedAmount("0")
                    .arrearsAmount("0")
                    .paidAmount("0")
                    .accountBalance("0")
                    .build()
            )
            .partyDetails(uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails.builder().build())
            .originatorType("NEW")
            .originatorName("Originator Name")
            .collectionOrder(Boolean.TRUE)
            .build();
    }
}
