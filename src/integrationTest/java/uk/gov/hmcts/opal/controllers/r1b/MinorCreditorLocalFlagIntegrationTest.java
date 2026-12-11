package uk.gov.hmcts.opal.controllers.r1b;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectBadRequestWithoutStatus;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.generated.model.PaymentHoldCommon;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "opal"})
@Sql(scripts = "classpath:db/insertData/insert_into_minor_creditors.sql", executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_minor_creditors.sql", executionPhase = AFTER_TEST_METHOD)
@Slf4j(topic = "opal.MinorCreditorLocalFlagIntegrationTest")
class MinorCreditorLocalFlagIntegrationTest extends AbstractIntegrationTest {

    private static final long MINOR_CREDITOR_ACCOUNT_ID = 607L;
    private static final short BUSINESS_UNIT_ID = 10;

    @Autowired
    private CreditorAccountRepository creditorAccountRepository;

    @MockitoBean
    private LoggingService loggingService;

    @BeforeEach
    void allowPdpoQueueing() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    @Test
    @JiraStory("PO-1992")
    @JiraEpic("PO-2234")
    @JiraTestKey("PO-5978")
    void patchMinorCreditorAccount_whenLocalDefaultEnabled_returns200() throws Exception {
        PatchMinorCreditorAccountRequest request = patchMinorCreditorAccountRequest();

        userStateStub.addPermissions(
            BUSINESS_UNIT_ID,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );

        ResultActions result = mockMvc.perform(patch("/minor-creditor-accounts/" + MINOR_CREDITOR_ACCOUNT_ID)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .contentType(MediaType.APPLICATION_JSON)
            .header("authorization", userStateStub.getBearerToken())
            .header("Business-Unit-Id", String.valueOf(BUSINESS_UNIT_ID))
            .header("If-Match", "\"1\"")
            .content(objectMapper.writeValueAsString(request)));

        String body = result.andReturn().getResponse().getContentAsString();
        log.info(":patchMinorCreditorAccount_whenLocalDefaultEnabled_returns200 body:\n{}",
            ToJsonString.toPrettyJson(body));

        result.andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.creditor_account_id").value(MINOR_CREDITOR_ACCOUNT_ID))
            .andExpect(jsonPath("$.party_details.party_id").value("99008"))
            .andExpect(jsonPath("$.party_details.individual_details.surname").value("Updated"))
            .andExpect(jsonPath("$.address.postcode").value("NW1 1AA"))
            .andExpect(jsonPath("$.payment.hold_payment").value(true));

        CreditorAccountEntity creditorAccount = getCurrentCreditorAccount();
        assertTrue(creditorAccount.isHoldPayout());
        assertEquals(3L, creditorAccount.getVersionNumber());
    }

    @Test
    @JiraStory("PO-2642")
    @JiraEpic("PO-2653")
    @JiraTestKey("PO-8664")
    void getMinorCreditorHistory_whenHistoryExists_returnsMergedHistoryItems() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        ResultActions result = mockMvc.perform(get("/minor-creditor-accounts/" + MINOR_CREDITOR_ACCOUNT_ID + "/history")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .queryParam("dateFrom", "2026-01-29")
            .queryParam("dateTo", "2026-01-31"));

        String body = result.andReturn().getResponse().getContentAsString();
        log.info(":getMinorCreditorHistory_whenHistoryExists_returnsMergedHistoryItems body:\n{}",
                 ToJsonString.toPrettyJson(body));

        result.andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"1\""))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.historyItems.length()").value(3))
            .andExpect(jsonPath("$.historyItems[0].type").value("Amendment"))
            .andExpect(jsonPath("$.historyItems[0].postedDetails.posted_date").value("2026-01-31T10:00:00"))
            .andExpect(jsonPath("$.historyItems[0].postedDetails.posted_by").value("AMENDUSR"))
            .andExpect(jsonPath("$.historyItems[0].details.attributeName").value("Hold Pay Out"))
            .andExpect(jsonPath("$.historyItems[0].details.oldValue").value("false"))
            .andExpect(jsonPath("$.historyItems[0].details.newValue").value("true"))
            .andExpect(jsonPath("$.historyItems[1].type").value("Note"))
            .andExpect(jsonPath("$.historyItems[1].postedDetails.posted_date").value("2026-01-30T09:00:00"))
            .andExpect(jsonPath("$.historyItems[1].details.noteText").value("Review creditor"))
            .andExpect(jsonPath("$.historyItems[2].type").value("Financial"))
            .andExpect(jsonPath("$.historyItems[2].postedDetails.posted_date").value("2026-01-29T08:00:00"))
            .andExpect(jsonPath("$.historyItems[2].amount").value(42.00))
            .andExpect(jsonPath("$.historyItems[2].details.transactionType.transactionType").value("PAYMNT"))
            .andExpect(jsonPath("$.historyItems[2].details.status.creditorTransactionStatus").value("C"))
            .andExpect(jsonPath("$.historyItems[2].details.accountNumber").value("HOLD1234"))
            .andExpect(jsonPath("$.historyItems[2].details.defendantAccountNumber").value("DEF123456"))
            .andExpect(jsonPath("$.historyItems[2].details.defendantAccountId").value(70000000000000L));
    }

    @Test
    @JiraStory("PO-2642")
    @JiraEpic("PO-2653")
    @JiraTestKey("PO-8666")
    void getMinorCreditorHistory_whenItemTypeInvalid_returns400ProblemResponse() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        ResultActions result = mockMvc.perform(get("/minor-creditor-accounts/" + MINOR_CREDITOR_ACCOUNT_ID + "/history")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .queryParam("itemTypes", "payment"));

        String body = result.andReturn().getResponse().getContentAsString();
        log.info(":getMinorCreditorHistory_whenItemTypeInvalid_returns400ProblemResponse body:\n{}",
                 ToJsonString.toPrettyJson(body));

        result.andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                "Invalid arguments were provided in the request",
                "https://hmcts.gov.uk/problems/illegal-argument"
            ));
    }

    @Test
    @JiraStory("PO-2642")
    @JiraEpic("PO-2653")
    @JiraTestKey("PO-8665")
    void getMinorCreditorHistory_whenDateFromAfterDateTo_returns400ProblemResponse() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        ResultActions result = mockMvc.perform(get("/minor-creditor-accounts/" + MINOR_CREDITOR_ACCOUNT_ID + "/history")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .queryParam("dateFrom", "2026-02-01")
            .queryParam("dateTo", "2026-01-31"));

        String body = result.andReturn().getResponse().getContentAsString();
        log.info(":getMinorCreditorHistory_whenDateFromAfterDateTo_returns400ProblemResponse body:\n{}",
                 ToJsonString.toPrettyJson(body));

        result.andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                "Invalid arguments were provided in the request",
                "https://hmcts.gov.uk/problems/illegal-argument"
            ));
    }

    private PatchMinorCreditorAccountRequest patchMinorCreditorAccountRequest() {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon()
                .partyId("99008")
                .organisationFlag(false)
                .individualDetails(new IndividualDetailsCommon()
                    .forenames("Creditor")
                    .surname("Updated")))
            .address(new AddressDetailsCommon()
                .addressLine1("99 Updated Road")
                .postcode("NW1 1AA"))
            .payment(new CreditorAccountPaymentDetailsCommon()
                .accountName("Creditor Updated")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("MC-REF-01")
                .payByBacs(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(true));
    }

    private CreditorAccountEntity getCurrentCreditorAccount() {
        return creditorAccountRepository.findById(MINOR_CREDITOR_ACCOUNT_ID).orElseThrow();
    }
}
