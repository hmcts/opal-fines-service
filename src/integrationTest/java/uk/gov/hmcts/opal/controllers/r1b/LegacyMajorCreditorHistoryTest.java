package uk.gov.hmcts.opal.controllers.r1b;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.SEARCH_AND_VIEW_ACCOUNTS;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.controllers.shared.util.UserStateUtil;
import uk.gov.hmcts.opal.dto.legacy.GetMajorCreditorAccountHeaderSummaryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.GetMajorCreditorAccountHistoryLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyMajorCreditorHistoryResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyMajorCreditorHistoryResponse.HistoryDetails;
import uk.gov.hmcts.opal.dto.legacy.LegacyMajorCreditorHistoryResponse.HistoryItem;
import uk.gov.hmcts.opal.dto.legacy.LegacyMajorCreditorHistoryResponse.TransactionStatusReference;
import uk.gov.hmcts.opal.dto.legacy.LegacyMajorCreditorHistoryResponse.TransactionTypeReference;
import uk.gov.hmcts.opal.dto.legacy.LegacyPostedDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@DisplayName("Major Creditor History Legacy Integration Tests")
class LegacyMajorCreditorHistoryTest extends AbstractIntegrationTest {

    private static final String AUTH_HEADER = "Bearer test-token";
    private static final String URL = "/major-creditor-accounts/{id}/history";
    private static final String GET_MAJOR_CREDITOR_ACCOUNT_HISTORY = "getMajorCreditorAccountHistory";
    private static final String GET_MAJOR_CREDITOR_ACCOUNT_HEADER_SUMMARY = "getMajorCreditorAccountHeaderSummary";
    private static final long MAJOR_CREDITOR_ACCOUNT_ID = 99264300000001L;

    @MockitoBean
    private UserStateService userStateService;

    @MockitoBean
    private GatewayService gatewayService;

    @MockitoBean
    private LoggingService loggingService;

    @BeforeEach
    void setUp() {
        when(userStateService.getUserStateFromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 77, SEARCH_AND_VIEW_ACCOUNTS));
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    @Test
    @DisplayName("PO-2659 INT.01 returns transaction history for major creditor from legacy")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10093")
    void getHistory_returnsLegacyTransactions() throws Exception {
        stubLegacyResponse();

        ResultActions result = getHistory();

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string(HttpHeaders.ETAG, "\"7\""))
            .andExpect(jsonPath("$.historyItems", hasSize(3)))
            .andExpect(jsonPath("$.historyItems[0].postedDetails.posted_date").value("2026-01-31T10:30:00"))
            .andExpect(jsonPath("$.historyItems[0].postedDetails.posted_by").value("MJUSR3"))
            .andExpect(jsonPath("$.historyItems[0].postedDetails.posted_by_name").value("Major User Three"))
            .andExpect(jsonPath("$.historyItems[0].type").value("Financial"))
            .andExpect(jsonPath("$.historyItems[0].amount").value(-31.00))
            .andExpect(jsonPath("$.historyItems[0].details.transactionType.transactionType").value("MADJ"))
            .andExpect(jsonPath("$.historyItems[0].details.transactionType.transactionTypeDisplayName")
                .value("Manual Adjustment"))
            .andExpect(jsonPath("$.historyItems[0].details.paymentReference").value("MJF003"))
            .andExpect(jsonPath("$.historyItems[0].details.status.creditorTransactionStatus").value("R"))
            .andExpect(jsonPath("$.historyItems[0].details.status.creditorTransactionStatusDisplayName")
                .value("Reversed"))
            .andExpect(jsonPath("$.historyItems[0].details.statusDate").value("2026-01-31T00:00:00"))
            .andExpect(jsonPath("$.historyItems[0].details.associatedRecordType").value("creditor_accounts"))
            .andExpect(jsonPath("$.historyItems[0].details.associatedRecordId").value("99264300000001"))
            .andExpect(jsonPath("$.historyItems[0].details.accountNumber").value("87654321"))
            .andExpect(jsonPath("$.historyItems[0].details.defendantAccountNumber").value("12345678"))
            .andExpect(jsonPath("$.historyItems[0].details.defendantAccountId").value(99000000000001L))
            .andExpect(jsonPath("$.historyItems[1].details.transactionType.transactionType").value("MADJ"));

        GetMajorCreditorAccountHistoryLegacyRequest request = captureLegacyRequest();
        assertThat(request.getCreditorAccountId()).isEqualTo(String.valueOf(MAJOR_CREDITOR_ACCOUNT_ID));
        assertThat(request.getFromDate()).isNull();
        assertThat(request.getToDate()).isNull();
        assertThat(request.getItemTypes()).containsExactly("Financial");
    }

    @Test
    @DisplayName("PO-2659 INT.05 and INT.06 forwards inclusive date filters to legacy")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10090")
    void getHistory_forwardsDateFiltersAndForcesFinancialItemType() throws Exception {
        stubLegacyResponse();

        getHistory("dateFrom", "2026-01-25", "dateTo", "2026-01-31", "itemTypes", "note")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.historyItems", hasSize(3)));

        GetMajorCreditorAccountHistoryLegacyRequest request = captureLegacyRequest();
        assertThat(request.getFromDate()).hasToString("2026-01-25");
        assertThat(request.getToDate()).hasToString("2026-01-31");
        assertThat(request.getItemTypes()).containsExactly("Financial");
    }

    @Test
    @DisplayName("PO-2659 returns 400 when dateFrom is after dateTo")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10094")
    void getHistory_whenDateRangeInvalidReturns400BeforeLegacyCall() throws Exception {
        getHistory("dateFrom", "2026-01-31", "dateTo", "2026-01-25")
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(gatewayService);
    }

    @Test
    @DisplayName("PO-2659 INT.10 requires Search and View Accounts permission in at least one business unit")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10089")
    void getHistory_enforcesPermission() throws Exception {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(UserStateUtil.noPermissionsUser());

        getHistory()
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(gatewayService);
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-2659 INT.11 returns only documented fields for legacy major creditor history")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10092")
    void getHistory_returnsOnlyDocumentedFields() throws Exception {
        stubLegacyResponse();

        getHistory().andExpect(status().isOk())
            .andExpect(jsonPath("$", allOf(aMapWithSize(1), hasKey("historyItems"))))
            .andExpect(jsonPath("$.historyItems", hasSize(3)))
            .andExpect(jsonPath("$.historyItems[*]", everyItem(allOf(
                aMapWithSize(4), hasKey("postedDetails"), hasKey("type"), hasKey("details"), hasKey("amount")
            ))))
            .andExpect(jsonPath("$.historyItems[*].postedDetails", everyItem(allOf(
                aMapWithSize(3), hasKey("posted_date"), hasKey("posted_by"), hasKey("posted_by_name")
            ))))
            .andExpect(jsonPath("$.historyItems[*].details", everyItem(allOf(
                aMapWithSize(9),
                hasKey("transactionType"),
                hasKey("paymentReference"),
                hasKey("status"),
                hasKey("statusDate"),
                hasKey("associatedRecordType"),
                hasKey("associatedRecordId"),
                hasKey("accountNumber"),
                hasKey("defendantAccountNumber"),
                hasKey("defendantAccountId")
            ))));
    }

    @Test
    @DisplayName("PO-2659 returns 404 when legacy gateway returns not found")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10087")
    void getHistory_whenLegacyGatewayReturnsNotFoundReturns404() throws Exception {
        stubGatewayException(HttpClientErrorException.create(
            HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null));

        getHistory()
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-11466 returns 404 when Legacy reports major creditor history account not found")
    @JiraStory("PO-11466")
    @JiraEpic("PO-11478")
    void getHistory_whenLegacyReportsAccountNotFoundReturns404WithoutHistoryData() throws Exception {
        LegacyMajorCreditorHistoryResponse response = LegacyMajorCreditorHistoryResponse.builder()
            .errorResponse(ErrorResponse.builder()
                .errorCode("-20013")
                .errorMessage("Account not found")
                .build())
            .build();
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, response, null, null));

        getHistory()
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.title").value("Entity Not Found"))
            .andExpect(jsonPath("$.historyItems").doesNotExist());
    }

    @Test
    @DisplayName("PO-11466 returns 404 when empty history belongs to an unknown account")
    @JiraStory("PO-11466")
    @JiraEpic("PO-11478")
    void getHistory_whenEmptyHistoryAndAccountNotFoundReturns404WithoutHistoryData() throws Exception {
        LegacyMajorCreditorHistoryResponse historyResponse = LegacyMajorCreditorHistoryResponse.builder()
            .historyItems(List.of())
            .build();
        GetMajorCreditorAccountHeaderSummaryLegacyResponse headerResponse =
            GetMajorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .errorResponse(ErrorResponse.builder()
                    .errorCode("-20013")
                    .errorMessage("Account not found")
                    .build())
                .build();
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, historyResponse, null, null));
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMajorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, headerResponse, null, null));

        getHistory()
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.historyItems").doesNotExist());
    }

    @Test
    @DisplayName("PO-11466 keeps 200 with empty history for an existing account")
    @JiraStory("PO-11466")
    @JiraEpic("PO-11478")
    void getHistory_whenEmptyHistoryAndAccountExistsReturns200() throws Exception {
        LegacyMajorCreditorHistoryResponse historyResponse = LegacyMajorCreditorHistoryResponse.builder()
            .historyItems(List.of())
            .build();
        GetMajorCreditorAccountHeaderSummaryLegacyResponse headerResponse =
            GetMajorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .majorCreditor(GetMajorCreditorAccountHeaderSummaryLegacyResponse.MajorCreditorLegacy.builder()
                    .creditorAccountId(MAJOR_CREDITOR_ACCOUNT_ID)
                    .build())
                .build();
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, historyResponse, null, null));
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMajorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, headerResponse, null, null));

        getHistory()
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.historyItems").isEmpty());
    }

    @Test
    @DisplayName("PO-11466 preserves 500 when empty-history account lookup has a Legacy procedure error")
    @JiraStory("PO-11466")
    @JiraEpic("PO-11478")
    void getHistory_whenEmptyHistoryAccountLookupHasProcedureFailureReturns500() throws Exception {
        LegacyMajorCreditorHistoryResponse historyResponse = LegacyMajorCreditorHistoryResponse.builder()
            .historyItems(List.of())
            .build();
        GetMajorCreditorAccountHeaderSummaryLegacyResponse headerResponse =
            GetMajorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .errorResponse(ErrorResponse.builder()
                    .errorCode("-6550")
                    .errorMessage("ORA-06550: procedure failure")
                    .build())
                .build();
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, historyResponse, null, null));
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMajorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, headerResponse, null, null));

        getHistory()
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @DisplayName("PO-2659 returns 408 when legacy gateway times out")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10085")
    void getHistory_whenLegacyGatewayTimesOutReturns408() throws Exception {
        stubGatewayException(HttpClientErrorException.create(
            HttpStatusCode.valueOf(408), "Request Timeout", HttpHeaders.EMPTY, null, null));

        getHistory()
            .andExpect(status().isRequestTimeout())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @DisplayName("PO-2659 returns 500 when legacy gateway is unavailable")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10091")
    void getHistory_whenLegacyGatewayUnavailableReturns500() throws Exception {
        stubGatewayException(HttpServerErrorException.create(
            HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable", HttpHeaders.EMPTY, null, null));

        getHistory()
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-2659 returns 500 when legacy gateway returns server error")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10086")
    void getHistory_whenLegacyGatewayReturnsServerErrorReturns500() throws Exception {
        stubGatewayException(HttpServerErrorException.create(
            HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", HttpHeaders.EMPTY, null, null));

        getHistory()
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-2659 INT.12 repeated legacy GETs return deterministic content")
    @JiraStory("PO-2659")
    @JiraEpic("PO-2655")
    @JiraTestKey("PO-10088")
    void getHistory_isDeterministicForStableLegacyData() throws Exception {
        stubLegacyResponse();

        String firstResponse = getHistory()
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        getHistory()
            .andExpect(status().isOk())
            .andExpect(content().json(firstResponse));
    }

    private void stubLegacyResponse() {
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, legacyResponse(), null, null));
    }

    private void stubGatewayException(RuntimeException exception) {
        when(gatewayService.postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            any(),
            isNull()
        )).thenThrow(exception);
    }

    private GetMajorCreditorAccountHistoryLegacyRequest captureLegacyRequest() {
        ArgumentCaptor<GetMajorCreditorAccountHistoryLegacyRequest> requestCaptor =
            ArgumentCaptor.forClass(GetMajorCreditorAccountHistoryLegacyRequest.class);
        verify(gatewayService).postToGateway(
            eq(GET_MAJOR_CREDITOR_ACCOUNT_HISTORY),
            eq(LegacyMajorCreditorHistoryResponse.class),
            requestCaptor.capture(),
            isNull()
        );
        return requestCaptor.getValue();
    }

    private ResultActions getHistory(String... queryParams) throws Exception {
        var request = get(URL, MAJOR_CREDITOR_ACCOUNT_ID)
            .accept(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.AUTHORIZATION, AUTH_HEADER);

        for (int index = 0; index < queryParams.length; index += 2) {
            request.queryParam(queryParams[index], queryParams[index + 1]);
        }

        return mockMvc.perform(request);
    }

    private LegacyMajorCreditorHistoryResponse legacyResponse() {
        return LegacyMajorCreditorHistoryResponse.builder()
            .version(BigInteger.valueOf(7L))
            .historyItems(List.of(
                historyItem("MJUSR3", "Major User Three", "MJF003", "MADJ", "Manual Adjustment",
                            LocalDateTime.of(2026, Month.JANUARY, 31, 10, 30), new BigDecimal("-31.00")),
                historyItem("MJUSR4", "Major User Four", "MJF004", "MADJ", "Manual Adjustment",
                            LocalDateTime.of(2026, Month.JANUARY, 31, 10, 30), new BigDecimal("31.00")),
                historyItem("MJUSR2", "Major User Two", "MJF002", "PAYMNT", "Payment",
                            LocalDateTime.of(2026, Month.JANUARY, 25, 9, 15), new BigDecimal("-25.50"))
            ))
            .build();
    }

    private HistoryItem historyItem(
        String postedBy,
        String postedByName,
        String paymentReference,
        String transactionType,
        String transactionTypeDisplayName,
        LocalDateTime postedDate,
        BigDecimal amount
    ) {
        return HistoryItem.builder()
            .postedDetails(new LegacyPostedDetails(postedDate, postedBy, postedByName))
            .type("Financial")
            .amount(amount)
            .details(HistoryDetails.builder()
                .transactionType(TransactionTypeReference.builder()
                    .transactionType(transactionType)
                    .transactionTypeDisplayName(transactionTypeDisplayName)
                    .build())
                .paymentReference(paymentReference)
                .status(TransactionStatusReference.builder()
                    .creditorTransactionStatus("R")
                    .creditorTransactionStatusDisplayName("Reversed")
                    .build())
                .statusDate(postedDate.toLocalDate())
                .associatedRecordType("creditor_accounts")
                .associatedRecordId(String.valueOf(MAJOR_CREDITOR_ACCOUNT_ID))
                .accountNumber("87654321")
                .defendantAccountNumber("12345678")
                .defendantAccountId(99000000000001L)
                .build())
            .build();
    }
}
