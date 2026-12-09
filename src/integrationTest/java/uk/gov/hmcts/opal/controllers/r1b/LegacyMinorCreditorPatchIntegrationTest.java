package uk.gov.hmcts.opal.controllers.r1b;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigInteger;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.dto.legacy.AddressDetailsLegacy;
import uk.gov.hmcts.opal.dto.legacy.GetMinorCreditorAccountHeaderSummaryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateMinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary;
import uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyCreditorAccountPaymentDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails;
import uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@Sql(scripts = "classpath:db/insertData/insert_into_minor_creditors.sql", executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_minor_creditors.sql", executionPhase = AFTER_TEST_METHOD)
@Slf4j(topic = "opal.LegacyMinorCreditorPatchIntegrationTest")
class LegacyMinorCreditorPatchIntegrationTest extends MinorCreditorControllerIntegrationTest
    implements Release1BEnabled {

    private static final String URL_BASE = "/minor-creditor-accounts";
    private static final long PATCH_MINOR_CREDITOR_ACCOUNT_ID = 607L;
    private static final short PATCH_MINOR_CREDITOR_BUSINESS_UNIT_ID = 10;
    private static final String UPDATE_MINOR_CREDITOR_ACCOUNT = "updateMinorCreditorAccount";
    private static final String GET_MINOR_CREDITOR_ACCOUNT = "getMinorCreditorAccount";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY = "getMinorCreditorAccountHeaderSummary";

    @Autowired
    private GatewayService gatewayService;

    @BeforeEach
    void stubCurrentMinorCreditorAccount() {
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        )).thenReturn(
            new GatewayService.Response<>(
                HttpStatus.OK,
                currentMinorCreditorAccountResponse()
            )
        );

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            eq(null)
        )).thenReturn(
            new GatewayService.Response<>(
                HttpStatus.OK,
                GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                    .businessUnit(
                        BusinessUnitSummary.builder()
                            .businessUnitId(
                                String.valueOf(PATCH_MINOR_CREDITOR_BUSINESS_UNIT_ID)
                            )
                            .build()
                    )
                    .build()
            )
        );
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7605")
    void patchMinorCreditor_success_returns200() throws Exception {
        authorisePatchUser();
        doReturn(new GatewayService.Response<>(HttpStatus.OK, legacyPatchResponse())).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        ResultActions resultActions = performLegacyPatch(PATCH_MINOR_CREDITOR_ACCOUNT_ID, "\"1\"");

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":patchMinorCreditor_success_returns200 body:\n{}",
            ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.creditor_account_id").value(PATCH_MINOR_CREDITOR_ACCOUNT_ID))
            .andExpect(jsonPath("$.party_details.party_id").value("99008"))
            .andExpect(jsonPath("$.party_details.organisation_flag").value(true))
            .andExpect(jsonPath("$.party_details.organisation_details.organisation_name").value("Updated Ltd"))
            .andExpect(jsonPath("$.address.address_line_1").value("99 Updated Road"))
            .andExpect(jsonPath("$.payment.account_name").value("Updated Account"))
            .andExpect(jsonPath("$.payment.sort_code").value("112233"))
            .andExpect(jsonPath("$.payment.account_number").value("12345678"))
            .andExpect(jsonPath("$.payment.account_reference").value("Ref-01"))
            .andExpect(jsonPath("$.payment.pay_by_bacs").value(true))
            .andExpect(jsonPath("$.payment.hold_payment").value(true));

        ArgumentCaptor<LegacyUpdateMinorCreditorAccountRequest> requestCaptor =
            ArgumentCaptor.forClass(LegacyUpdateMinorCreditorAccountRequest.class);

        verify(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            requestCaptor.capture(),
            eq(null)
        );

        LegacyUpdateMinorCreditorAccountRequest legacyRequest = requestCaptor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("607", legacyRequest.getCreditorAccountId());
        org.junit.jupiter.api.Assertions.assertEquals("10", legacyRequest.getBusinessUnitId());
        org.junit.jupiter.api.Assertions.assertEquals("L010JG", legacyRequest.getBusinessUnitUserId());
        org.junit.jupiter.api.Assertions.assertEquals(BigInteger.ONE, legacyRequest.getAccountVersion());
        org.junit.jupiter.api.Assertions.assertEquals("99008", legacyRequest.getPartyDetails().getPartyId());
        org.junit.jupiter.api.Assertions.assertEquals("Updated Ltd",
            legacyRequest.getPartyDetails().getOrganisationDetails().getOrganisationName());
        org.junit.jupiter.api.Assertions.assertEquals("99 Updated Road", legacyRequest.getAddress().getAddressLine1());
        org.junit.jupiter.api.Assertions.assertEquals("112233", legacyRequest.getPayment().getSortCode());
        org.junit.jupiter.api.Assertions.assertEquals("12345678", legacyRequest.getPayment().getAccountNumber());
        org.junit.jupiter.api.Assertions.assertEquals("Ref-01", legacyRequest.getPayment().getAccountReference());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, legacyRequest.getPayment().getPayByBacs());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, legacyRequest.getPayment().getHoldPayment());
    }

    @Test
    @JiraStory("PO-11669")
    @JiraEpic("PO-11478")
    void patchMinorCreditor_holdOnlyWithPaymentHoldPermission_returns200() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(
            PATCH_MINOR_CREDITOR_BUSINESS_UNIT_ID,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );

        when(gatewayService.postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        )).thenReturn(
            new GatewayService.Response<>(
                HttpStatus.OK,
                legacyHoldOnlyPatchResponse()
            )
        );

        ResultActions resultActions = performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"1\"",
            holdOnlyPatchRequest()
        );

        resultActions
            .andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.creditor_account_id")
                .value(PATCH_MINOR_CREDITOR_ACCOUNT_ID))
            .andExpect(jsonPath("$.payment.hold_payment").value(true));

        ArgumentCaptor<LegacyUpdateMinorCreditorAccountRequest> requestCaptor =
            ArgumentCaptor.forClass(LegacyUpdateMinorCreditorAccountRequest.class);

        verify(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            requestCaptor.capture(),
            eq(null)
        );

        LegacyUpdateMinorCreditorAccountRequest legacyRequest =
            requestCaptor.getValue();

        org.junit.jupiter.api.Assertions.assertEquals(
            Boolean.TRUE,
            legacyRequest.getPayment().getHoldPayment()
        );
        org.junit.jupiter.api.Assertions.assertEquals(
            "Hold Test",
            legacyRequest.getPayment().getAccountName()
        );
        org.junit.jupiter.api.Assertions.assertEquals(
            "123456",
            legacyRequest.getPayment().getSortCode()
        );
        org.junit.jupiter.api.Assertions.assertEquals(
            "12345678",
            legacyRequest.getPayment().getAccountNumber()
        );
        org.junit.jupiter.api.Assertions.assertEquals(
            "HOLDREF",
            legacyRequest.getPayment().getAccountReference()
        );
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7603")
    void patchMinorCreditor_notFound_returns404() throws Exception {
        authorisePatchUser();
        doThrow(HttpClientErrorException.create(
            HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null)).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"1\""
        )
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7606")
    void patchMinorCreditor_timeout_returns408() throws Exception {
        authorisePatchUser();
        doThrow(HttpClientErrorException.create(
            HttpStatusCode.valueOf(408), "Request Timeout", HttpHeaders.EMPTY, null, null)).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"1\""
        )
            .andExpect(status().isRequestTimeout())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7607")
    void patchMinorCreditor_staleVersion_returns409() throws Exception {
        authorisePatchUser();
        doThrow(HttpClientErrorException.create(
            HttpStatus.CONFLICT, "Conflict", HttpHeaders.EMPTY, null, null)).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"2\""
        )
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7608")
    void patchMinorCreditor_serviceUnavailable_returns503() throws Exception {
        authorisePatchUser();
        doThrow(HttpServerErrorException.create(
            HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable", HttpHeaders.EMPTY, null, null)).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"1\""
        )
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    @Test
    @JiraStory("PO-1915")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-7604")
    void patchMinorCreditor_serverError_returns500() throws Exception {
        authorisePatchUser();
        doThrow(HttpServerErrorException.create(
            HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", HttpHeaders.EMPTY, null, null)).when(gatewayService).postToGateway(
            eq(UPDATE_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );

        performLegacyPatch(
            PATCH_MINOR_CREDITOR_ACCOUNT_ID,
            "\"1\""
        )
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    private LegacyGetMinorCreditorAccountResponse currentMinorCreditorAccountResponse() {

        return LegacyGetMinorCreditorAccountResponse.builder()
            .accountVersion(BigInteger.ONE)
            .creditorAccountId(PATCH_MINOR_CREDITOR_ACCOUNT_ID)
            .partyDetails(
                LegacyPartyDetails.builder()
                    .partyId("99008")
                    .organisationFlag(false)
                    .individualDetails(
                        IndividualDetails.builder()
                            .title("Ms")
                            .forenames("Hold")
                            .surname("Tester")
                            .build()
                    )
                    .build()
            )
            .address(
                AddressDetailsLegacy.builder()
                    .addressLine1("44 Hold St.")
                    .addressLine2("Holdton")
                    .addressLine3("Held")
                    .postcode("HE1 2LD")
                    .build()
            )
            .payment(
                LegacyCreditorAccountPaymentDetails.builder()
                    .accountName("Hold Test")
                    .sortCode("123456")
                    .accountNumber("12345678")
                    .accountReference("HOLDREF")
                    .payByBacs(true)
                    .holdPayment(false)
                    .build()
            )
            .build();
    }

    private void authorisePatchUser() {
        userStateStub.setupWithNoPermissions();

        userStateStub.addPermissions(
            PATCH_MINOR_CREDITOR_BUSINESS_UNIT_ID,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );
    }

    private PatchMinorCreditorAccountRequest holdOnlyPatchRequest() {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(
                new PartyDetailsCommon()
                    .partyId("99008")
                    .organisationFlag(false)
                    .individualDetails(
                        new uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon()
                            .title("Ms")
                            .forenames("Hold")
                            .surname("Tester")
                    )
            )
            .address(
                new AddressDetailsCommon()
                    .addressLine1("44 Hold St.")
                    .addressLine2("Holdton")
                    .addressLine3("Held")
                    .postcode("HE1 2LD")
            )
            .payment(
                new CreditorAccountPaymentDetailsCommon()
                    .payByBacs(true)
                    .holdPayment(true)
            );
    }

    private LegacyUpdateMinorCreditorAccountResponse legacyHoldOnlyPatchResponse() {
        return LegacyUpdateMinorCreditorAccountResponse.builder()
            .accountVersion(BigInteger.valueOf(2))
            .creditorAccountId(PATCH_MINOR_CREDITOR_ACCOUNT_ID)
            .partyDetails(
                LegacyPartyDetails.builder()
                    .partyId("99008")
                    .organisationFlag(false)
                    .individualDetails(
                        IndividualDetails.builder()
                            .title("Ms")
                            .forenames("Hold")
                            .surname("Tester")
                            .build()
                    )
                    .build()
            )
            .address(
                AddressDetailsLegacy.builder()
                    .addressLine1("44 Hold St.")
                    .addressLine2("Holdton")
                    .addressLine3("Held")
                    .postcode("HE1 2LD")
                    .build()
            )
            .payment(
                LegacyCreditorAccountPaymentDetails.builder()
                    .accountName("Hold Test")
                    .sortCode("123456")
                    .accountNumber("12345678")
                    .accountReference("HOLDREF")
                    .payByBacs(true)
                    .holdPayment(true)
                    .build()
            )
            .build();
    }

    private ResultActions performLegacyPatch(
        long creditorAccountId,
        String ifMatch
    ) throws Exception {
        return performLegacyPatch(
            creditorAccountId,
            ifMatch,
            patchMinorCreditorLegacyRequest()
        );
    }

    private ResultActions performLegacyPatch(
        long creditorAccountId,
        String ifMatch,
        PatchMinorCreditorAccountRequest request
    ) throws Exception {
        return mockMvc.perform(
            patch(URL_BASE + "/" + creditorAccountId)
                .contentType(MediaType.APPLICATION_JSON)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("If-Match", ifMatch)
                .header(
                    "Business-Unit-Id",
                    String.valueOf(PATCH_MINOR_CREDITOR_BUSINESS_UNIT_ID)
                )
                .content(objectMapper.writeValueAsString(request))
        );
    }

    private LegacyUpdateMinorCreditorAccountResponse legacyPatchResponse() {
        return LegacyUpdateMinorCreditorAccountResponse.builder()
            .accountVersion(BigInteger.valueOf(2))
            .creditorAccountId(PATCH_MINOR_CREDITOR_ACCOUNT_ID)
            .partyDetails(LegacyPartyDetails.builder()
                .partyId("99008")
                .organisationFlag(true)
                .organisationDetails(OrganisationDetails.builder().organisationName("Updated Ltd").build())
                .build())
            .address(AddressDetailsLegacy.builder()
                .addressLine1("99 Updated Road")
                .addressLine2("Updated Area")
                .addressLine3("Updated Town")
                .postcode("NW1 1AA")
                .build())
            .payment(LegacyCreditorAccountPaymentDetails.builder()
                .accountName("Updated Account")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("Ref-01")
                .payByBacs(true)
                .holdPayment(true)
                .build())
            .build();
    }

    private PatchMinorCreditorAccountRequest patchMinorCreditorLegacyRequest() {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon()
                .partyId("99008")
                .organisationFlag(true)
                .organisationDetails(new OrganisationDetailsCommon().organisationName("Updated Ltd")))
            .address(new AddressDetailsCommon()
                .addressLine1("99 Updated Road")
                .addressLine2("Updated Area")
                .addressLine3("Updated Town")
                .postcode("NW1 1AA"))
            .payment(new CreditorAccountPaymentDetailsCommon()
                .accountName("Updated Account")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("Ref-01")
                .payByBacs(true)
                .holdPayment(true));
    }
}
