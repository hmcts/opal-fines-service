package uk.gov.hmcts.opal.controllers.r1c;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.MANAGE_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.SEARCH_AND_VIEW_ACCOUNTS;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.VIEW_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE_ENABLED_PROPERTY;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.AbstractIntegrationWithSecurityTest;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.client.service.UserStateClientService;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@DisplayName("PO-10584 third-party suspense repayment")
@Sql("classpath:db/insertData/insert_suspense_repayment.sql")
@Sql(scripts = "classpath:db/deleteData/delete_suspense_repayment.sql", executionPhase = AFTER_TEST_METHOD)
@TestPropertySource(properties = {
    "launchdarkly.enabled=false",
    "launchdarkly.default-flag-values.release-1c-suspense=true",
    "launchdarkly.default-flag-values.is-legacy-mode=false"
})
class SuspenseRepaymentIntegrationTest extends AbstractIntegrationWithSecurityTest {

    private static final String URL = "/suspense-items/{suspense_item_id}/repay-third-party";
    private static final String NO_FEE_ITEM_VERSION = "7";
    private static final String BUSINESS_UNIT_HEADER = "Business-Unit-Id";
    private static final short BUSINESS_UNIT_ID = 32759;
    private static final short OTHER_BUSINESS_UNIT_ID = 32760;
    private static final long COURT_FEE_ITEM_ID = 9_990_001_058_401L;
    private static final long NO_FEE_ITEM_ID = 9_990_001_058_402L;
    private static final long ORIGINAL_RECEIPT_ID = 9_997_001_058_401L;
    private static final String NOTE = "Synthetic PO-10584 repayment note";
    private static final String ORGANISATION_NAME = "Synthetic PO10584 Organisation";
    private static final String CHEQUE_REQUEST = """
        {
          "amount": 75.00,
          "party_details": {
            "organisation_flag": false,
            "individual_details": {"title": "Mx", "forenames": "Synthetic", "surname": "PO10584"}
          },
          "address": {"address_line_1": "Synthetic Address", "postcode": "ZZ00 0ZZ"},
          "payment": {"pay_by_bacs": false},
          "note_text": "Synthetic PO-10584 repayment note"
        }
        """;
    private static final String BACS_REQUEST = """
        {
          "amount": 75.00,
          "party_details": {
            "organisation_flag": true,
            "organisation_details": {"organisation_name": "Synthetic PO10584 Organisation"}
          },
          "payment": {
            "pay_by_bacs": true, "account_name": "Synthetic Payee", "sort_code": "000000",
            "account_number": "00000000", "account_reference": "SyntheticRef"
          },
          "note_text": "Synthetic PO-10584 repayment note"
        }
        """;

    @MockitoBean
    private LoggingService loggingService;

    @MockitoBean
    private UserStateClientService userStateClientService;

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    @BeforeEach
    void allowRepayment() {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, MANAGE_SUSPENSE_ITEMS);
        when(userStateClientService.getUserStateByAuthenticationToken(any()))
            .thenAnswer(invocation -> Optional.of(userStateStub.getUserState()));
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Commits cheque repayment, control total and receipt using the flushed post-repayment balance")
    void commitsRepaymentAndLogsCollectionOnce() throws Exception {
        assertThat(version(COURT_FEE_ITEM_ID)).isNull();
        JsonNode response = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "\"1\"", CHEQUE_REQUEST), 2);
        assertJsonResponseMatchesBundledSpec(response, URL, "post", 201, MediaType.APPLICATION_JSON_VALUE);

        long accountId = response.required("creditor_account_id").longValue();
        long partyId = response.required("party_id").longValue();
        long repaymentId = response.required("suspense_transaction_id").longValue();
        Map<String, Object> party = jdbcTemplate.queryForMap("SELECT * FROM parties WHERE party_id = ?", partyId);
        assertThat(party).containsEntry("organisation", false).containsEntry("account_type", "Creditor")
            .containsEntry("forenames", "Synthetic").containsEntry("surname", "PO10584").containsEntry("title", "Mx")
            .containsEntry("address_line_1", "Synthetic Address").containsEntry("postcode", "ZZ00 0ZZ");
        assertAccount(accountId, partyId, false);
        assertTransactions(response, accountId, repaymentId, "CHEQUE");

        Map<String, Object> suspense = jdbcTemplate.queryForMap(
            "SELECT * FROM suspense_transactions WHERE suspense_transaction_id = ?", repaymentId);
        assertThat(suspense).containsEntry("suspense_item_id", COURT_FEE_ITEM_ID)
            .containsEntry("transaction_type", "RP").containsEntry("amount", new BigDecimal("-75.00"))
            .containsEntry("associated_record_type", "creditor_accounts")
            .containsEntry("associated_record_id", Long.toString(accountId));
        Map<String, Object> note = jdbcTemplate.queryForMap(
            "SELECT * FROM notes WHERE note_id = ?", response.required("note_id").longValue());
        assertThat(note).containsEntry("note_type", "AA").containsEntry("note_text", NOTE)
            .containsEntry("associated_record_type", "suspense_items")
            .containsEntry("associated_record_id", Long.toString(COURT_FEE_ITEM_ID))
            .containsEntry("posted_by", "L032759JG")
            .containsEntry("posted_by_name", userStateStub.getUserState().getUsername());

        Map<String, Object> controlTotal = jdbcTemplate.queryForMap(
            "SELECT * FROM control_totals WHERE control_total_id = ?",
            response.required("control_total_id").longValue());
        assertThat(controlTotal).containsEntry("item_number", 82)
            .containsEntry("associated_record_type", "suspense_transactions")
            .containsEntry("associated_record_id", Long.toString(repaymentId))
            .containsEntry("amount", new BigDecimal("-75.00"));
        assertThat(version(COURT_FEE_ITEM_ID)).isEqualTo(2L);
        assertThat(feeCount()).isEqualTo((short) 3);
        long receiptId = response.required("court_fee_received_id").longValue();
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM court_fees_received WHERE court_fee_received_id = ?",
            receiptId)).containsEntry("overpayment", true).containsEntry("suspense_transaction_id", repaymentId)
            .containsEntry("number_of_items", 0);
        assertPdplEvent(accountId);
        verify(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_SUSPENSE, RELEASE_1C_SUSPENSE_ENABLED_PROPERTY, false);
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Repays the full suspense balance, removes court-fee receipts and increments the version")
    void repaysFullBalanceAndRemovesCourtFeeReceipts() throws Exception {
        JsonNode response = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace("75.00", "250.00")), 2);

        assertThat(response.has("court_fee_received_id")).isFalse();
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COALESCE(SUM(amount), 0) FROM suspense_transactions WHERE suspense_item_id = ?
            """, BigDecimal.class, COURT_FEE_ITEM_ID)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM court_fees_received WHERE business_unit_id = ?", Integer.class, BUSINESS_UNIT_ID))
            .isZero();
        assertThat(version(COURT_FEE_ITEM_ID)).isEqualTo(2L);

        long repaymentId = response.required("suspense_transaction_id").longValue();
        Map<String, Object> controlTotal = jdbcTemplate.queryForMap(
            "SELECT * FROM control_totals WHERE control_total_id = ?",
            response.required("control_total_id").longValue());
        assertThat(controlTotal).containsEntry("item_number", 82)
            .containsEntry("associated_record_type", "suspense_transactions")
            .containsEntry("associated_record_id", Long.toString(repaymentId))
            .containsEntry("amount", new BigDecimal("-250.00"));
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Keeps the same overpayment receipt while a remainder exists, then deletes it at zero remainder")
    void keepsAndDeletesExistingOverpaymentReceipt() throws Exception {
        JsonNode first = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST), 2);
        long receiptId = first.required("court_fee_received_id").longValue();
        JsonNode second = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "2",
            CHEQUE_REQUEST.replace("75.00", "10.00")), 3);
        assertThat(second.has("court_fee_received_id")).isFalse();
        assertThat(overpaymentReceiptIds()).containsExactly(receiptId);

        JsonNode third = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "3",
            CHEQUE_REQUEST.replace("75.00", "15.00")), 4);
        assertThat(third.has("court_fee_received_id")).isFalse();
        assertThat(overpaymentReceiptIds()).isEmpty();
        assertThat(feeCount()).isEqualTo((short) 3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Commits BACS repayment without a court fee even when the PDPL queue is unavailable")
    void commitsBacsWhenLoggingUnavailable(boolean queueThrows) throws Exception {
        if (queueThrows) {
            when(loggingService.personalDataAccessLogAsync(any())).thenThrow(new IllegalStateException("Unavailable"));
        } else {
            when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);
        }

        JsonNode response = result(repay(NO_FEE_ITEM_ID, BUSINESS_UNIT_ID, NO_FEE_ITEM_VERSION, BACS_REQUEST), 8);
        assertJsonResponseMatchesBundledSpec(response, URL, "post", 201, MediaType.APPLICATION_JSON_VALUE);
        assertThat(response.has("court_fee_received_id")).isFalse();
        long accountId = response.required("creditor_account_id").longValue();
        long partyId = response.required("party_id").longValue();
        assertAccount(accountId, partyId, true);
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM parties WHERE party_id = ?", partyId))
            .containsEntry("organisation", true).containsEntry("organisation_name", "Synthetic PO10584 Organisation");
        assertTransactions(response, accountId, response.required("suspense_transaction_id").longValue(), "BACS");
        assertThat(version(NO_FEE_ITEM_ID)).isEqualTo(8L);
        assertPdplEvent(accountId);
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Shows the repayment credit as paid out even when the BACS debit sorts first by posting date")
    void showsRepaymentCreditAsPaidOut() throws Exception {
        userStateStub.addPermissions(BUSINESS_UNIT_ID, SEARCH_AND_VIEW_ACCOUNTS);
        JsonNode response = result(repay(NO_FEE_ITEM_ID, BUSINESS_UNIT_ID, NO_FEE_ITEM_VERSION, BACS_REQUEST), 8);
        long accountId = response.required("creditor_account_id").longValue();
        long paymentId = response.required("creditor_transactions").get(1).longValue();
        jdbcTemplate.update("""
            UPDATE creditor_transactions SET posted_date = posted_date - INTERVAL '1 second'
            WHERE creditor_transaction_id = ?
            """, paymentId);

        mockMvc.perform(get("/minor-creditor-accounts/{id}/header-summary", accountId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.financials.paid_out").value(75.00));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "250.01", "\"75.00\""})
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rejects invalid amounts and amounts greater than the balance without writing or logging")
    void rejectsInvalidAmounts(String amount) throws Exception {
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST.replace("75.00", amount)));
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Requires correctly shaped party and payment details and both headers")
    void rejectsInvalidBodyAndHeaders() throws Exception {
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace("\"organisation_flag\": false", "\"organisation_flag\": true")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace("\"pay_by_bacs\": false", "\"pay_by_bacs\": true")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace("\"pay_by_bacs\": false", "\"pay_by_bacs\": false, \"hold_payment\": true")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace(NOTE, "")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", "{"));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "\"1\"2", CHEQUE_REQUEST));
        assertBadRequest(mockMvc.perform(authenticatedRequest(COURT_FEE_ITEM_ID, CHEQUE_REQUEST)
            .header(BUSINESS_UNIT_HEADER, BUSINESS_UNIT_ID)));
        assertBadRequest(mockMvc.perform(authenticatedRequest(COURT_FEE_ITEM_ID, CHEQUE_REQUEST)
            .header(HttpHeaders.IF_MATCH, "1")));
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rejects missing individual surname, organisation name and note")
    void rejectsMissingMandatoryNamesAndNote() throws Exception {
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            withoutField(CHEQUE_REQUEST, "party_details", "individual_details", "surname")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            withoutField(BACS_REQUEST, "party_details", "organisation_details", "organisation_name")));
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", withoutField(CHEQUE_REQUEST, "note_text")));
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Accepts a note at the 1000-character limit")
    void acceptsMaximumLengthNote() throws Exception {
        String note = "N".repeat(1000);
        JsonNode response = result(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace(NOTE, note)), 2);

        assertThat(jdbcTemplate.queryForObject("SELECT LENGTH(note_text) FROM notes WHERE note_id = ?",
            Integer.class, response.required("note_id").longValue())).isEqualTo(1000);
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rejects a note over the 1000-character limit")
    void rejectsNoteOverMaximumLength() throws Exception {
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            CHEQUE_REQUEST.replace(NOTE, "N".repeat(1001))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"account_name", "sort_code", "account_number", "account_reference"})
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rejects BACS requests with each required bank field missing")
    void rejectsBacsWhenRequiredBankFieldIsMissing(String field) throws Exception {
        assertBadRequest(repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1",
            withoutField(BACS_REQUEST, "payment", field)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Keeps sensitive request data out of validation responses and logs")
    void redactsValidationErrors(boolean malformed) throws Exception {
        String body = malformed
            ? BACS_REQUEST.replace("\"" + NOTE + "\"", "SyntheticInvalidToken")
            : BACS_REQUEST.replace("\"note_text\"", "\"SyntheticUnexpectedField\"");
        Logger applicationLogger = (Logger) LoggerFactory.getLogger("opal");
        ListAppender<ILoggingEvent> diagnostics = new ListAppender<>();
        diagnostics.start();
        applicationLogger.addAppender(diagnostics);
        String response;
        try {
            response = repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/json-schema-validation"))
                .andExpect(jsonPath("$.detail").value("The request does not conform to the required JSON schema"))
                .andReturn().getResponse().getContentAsString();
        } finally {
            applicationLogger.detachAppender(diagnostics);
            diagnostics.stop();
        }

        String messages = diagnostics.list.stream()
            .map(event -> event.getFormattedMessage() + ThrowableProxyUtil.asString(event.getThrowableProxy()))
            .collect(Collectors.joining("\n"));
        assertThat(messages).contains("JsonSchemaValidationException");
        assertThat(List.of(messages, response)).allSatisfy(value -> assertThat(value)
            .doesNotContain("Synthetic Payee", "SyntheticRef", "\"00000000\"",
                "SyntheticInvalidToken", "SyntheticUnexpectedField"));
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Returns conflict for a stale If-Match without changing repayment state")
    void rejectsStaleVersion() throws Exception {
        repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "2", CHEQUE_REQUEST)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/optimistic-locking"));
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Only one of two concurrent repayments using the same version can commit")
    void rejectsConcurrentRepaymentUsingTheSameVersion() throws Exception {
        var start = new CyclicBarrier(2);
        Callable<Integer> repay = () -> {
            start.await(10, TimeUnit.SECONDS);
            return repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST)
                .andReturn().getResponse().getStatus();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(repay);
            var second = executor.submit(repay);
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(version(COURT_FEE_ITEM_ID)).isEqualTo(2L);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM creditor_accounts WHERE business_unit_id = ?",
            Integer.class, BUSINESS_UNIT_ID)).isOne();
        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Checks Manage Suspense Items for the supplied BU and checks the item's BU")
    void rejectsRequestsWithoutAccessToSuppliedUnitOrItem() throws Exception {
        repay(COURT_FEE_ITEM_ID, OTHER_BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST)
            .andExpect(status().isForbidden()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        userStateStub.addPermissions(OTHER_BUSINESS_UNIT_ID, MANAGE_SUSPENSE_ITEMS);
        repay(COURT_FEE_ITEM_ID, OTHER_BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST).andExpect(status().isNotFound());
        repay(1L, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST).andExpect(status().isNotFound());

        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, VIEW_SUSPENSE_ITEMS);
        repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST)
            .andExpect(status().isForbidden()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Requires a valid access token")
    void rejectsMissingOrInvalidToken() throws Exception {
        mockMvc.perform(request(COURT_FEE_ITEM_ID, CHEQUE_REQUEST)
            .header(BUSINESS_UNIT_HEADER, BUSINESS_UNIT_ID).header(HttpHeaders.IF_MATCH, "1"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(request(COURT_FEE_ITEM_ID, CHEQUE_REQUEST)
            .header(BUSINESS_UNIT_HEADER, BUSINESS_UNIT_ID).header(HttpHeaders.IF_MATCH, "1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
            .andExpect(status().isUnauthorized());
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Evaluates the suspense flag once and blocks repayment when disabled")
    void blocksWhenFlagDisabled() throws Exception {
        doReturn(false).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_SUSPENSE, RELEASE_1C_SUSPENSE_ENABLED_PROPERTY, false);
        repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/feature-disabled"));
        verify(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_SUSPENSE, RELEASE_1C_SUSPENSE_ENABLED_PROPERTY, false);
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Blocks Legacy mode even when the suspense flag is enabled")
    void blocksLegacyMode() throws Exception {
        doReturn(true).when(featureToggleApi).isFeatureEnabled("is-legacy-mode");
        repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", CHEQUE_REQUEST)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/feature-disabled"));
        assertNoRepayment();
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Publishes the repayment operation under the existing Suspense Items tag with a conflict response")
    void publishesRepaymentContract() throws Exception {
        var response = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse();
        var document = objectMapper.readTree(response.getContentAsString());
        var paths = document.path("paths");
        var operation = paths.path(URL).path("post");
        assertThat(operation.at("/tags/0").asString()).isEqualTo("Suspense Items");
        var scheme = document.at("/components/securitySchemes/permissionsSuspenseItems");
        assertThat(scheme.path("type").asString()).isEqualTo("http");
        assertThat(scheme.path("scheme").asString()).isEqualTo("bearer");
        assertThat(scheme.path("bearerFormat").asString()).isEqualTo("JWT");
        assertThat(operation.at("/security/0/permissionsSuspenseItems/0").asString())
            .isEqualTo("Manage Suspense Items (in the specified BU)");
        assertThat(operation.path("responses").has("409")).isTrue();
        assertThat(paths.has("/suspense-items/{id}/transaction")).isFalse();
        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rolls back JPA and procedure writes when the procedure's final version update fails")
    void rollsBackWhenProcedureFails() throws Exception {
        assertRollbackWithConstraint("suspense_items",
            "suspense_item_id <> 9990001058401 OR version_number <> 2", CHEQUE_REQUEST);
    }

    @Test
    @JiraStory("PO-10584")
    @JiraEpic("PO-2997")
    @DisplayName("Rolls back a failed BACS write and keeps bank details out of JDBC and application logs")
    void rollsBackAndRedactsBacsDetailsWhenJpaFlushFails() throws Exception {
        Logger rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> diagnostics = new ListAppender<>();
        diagnostics.start();
        rootLogger.addAppender(diagnostics);
        try {
            assertRollbackWithConstraint("creditor_accounts", "business_unit_id <> 32759 OR NOT repayment",
                BACS_REQUEST);
        } finally {
            rootLogger.detachAppender(diagnostics);
            diagnostics.stop();
        }

        assertThat(diagnostics.list).anySatisfy(event -> {
            assertThat(event.getLoggerName()).isEqualTo("org.hibernate.orm.jdbc.error");
            assertThat(event.getFormattedMessage()).contains("23514");
        }).anySatisfy(event -> {
            assertThat(event.getLoggerName()).isEqualTo("opal.OpalGlobalExceptionHandler");
            assertThat(ThrowableProxyUtil.asString(event.getThrowableProxy()))
                .contains("Unable to persist the suspense repayment");
        });
        assertThat(diagnostics.list).allSatisfy(event -> {
            String message = event.getFormattedMessage() + ThrowableProxyUtil.asString(event.getThrowableProxy());
            assertThat(message).doesNotContain("Failing row contains", "Synthetic Payee", "SyntheticRef",
                "\"000000\"", "\"00000000\"", ", 000000,", ", 00000000,");
        });
    }

    private void assertRollbackWithConstraint(String table, String check, String requestBody) throws Exception {
        String constraint = "po_10584_test_reject_repayment";
        jdbcTemplate.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + constraint + " CHECK (" + check + ")");
        try {
            String response = repay(COURT_FEE_ITEM_ID, BUSINESS_UNIT_ID, "1", requestBody)
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn().getResponse().getContentAsString();
            assertThat(response).doesNotContain("p_suspense_court_fees_and_control_totals", constraint,
                "Synthetic Payee", "SyntheticRef");
            assertNoRepayment();
        } finally {
            jdbcTemplate.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + constraint);
        }
    }

    private MockHttpServletRequestBuilder request(long itemId, String body) {
        return post(URL, itemId).contentType(MediaType.APPLICATION_JSON)
            .header("X-User-IP", "203.0.113.21").content(body);
    }

    private String withoutField(String body, String... path) throws Exception {
        ObjectNode request = (ObjectNode) objectMapper.readTree(body);
        ObjectNode parent = request;
        for (int i = 0; i < path.length - 1; i++) {
            parent = (ObjectNode) parent.path(path[i]);
        }
        parent.remove(path[path.length - 1]);
        return objectMapper.writeValueAsString(request);
    }

    private MockHttpServletRequestBuilder authenticatedRequest(long itemId, String body) {
        return request(itemId, body)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken);
    }

    private ResultActions repay(long itemId, short businessUnitId, String ifMatch, String body) throws Exception {
        return mockMvc.perform(authenticatedRequest(itemId, body)
            .header(BUSINESS_UNIT_HEADER, businessUnitId).header(HttpHeaders.IF_MATCH, ifMatch));
    }

    private JsonNode result(ResultActions request, int version) throws Exception {
        return objectMapper.readTree(request.andExpect(status().isCreated())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.suspense_item_version").value(version))
            .andReturn().getResponse().getContentAsString());
    }

    private void assertBadRequest(ResultActions request) throws Exception {
        request.andExpect(status().isBadRequest()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        assertNoRepayment();
    }

    private void assertNoRepayment() {
        assertThat(version(COURT_FEE_ITEM_ID)).isNull();
        assertThat(feeCount()).isEqualTo((short) 5);
        assertThat(overpaymentReceiptIds()).isEmpty();
        for (String table : new String[] {"creditor_accounts", "account_number_index", "control_totals"}) {
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE business_unit_id = ?",
                Integer.class, BUSINESS_UNIT_ID)).isZero();
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM parties WHERE surname = 'PO10584'",
            Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM parties WHERE organisation_name = ?",
            Integer.class, ORGANISATION_NAME)).isZero();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM creditor_transactions WHERE posted_by = 'L032759JG'", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notes WHERE note_text = ?", Integer.class, NOTE))
            .isZero();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM suspense_transactions WHERE suspense_item_id = ? AND transaction_type = 'RP'",
            Integer.class, COURT_FEE_ITEM_ID)).isZero();
        verifyNoInteractions(loggingService);
    }

    private Long version(long itemId) {
        return jdbcTemplate.queryForObject(
            "SELECT version_number FROM suspense_items WHERE suspense_item_id = ?", Long.class, itemId);
    }

    private Short feeCount() {
        return jdbcTemplate.queryForObject(
            "SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = ?",
            Short.class, ORIGINAL_RECEIPT_ID);
    }

    private List<Long> overpaymentReceiptIds() {
        return jdbcTemplate.queryForList(
            "SELECT court_fee_received_id FROM court_fees_received WHERE business_unit_id = ? AND overpayment",
            Long.class, BUSINESS_UNIT_ID);
    }

    private void assertAccount(long accountId, long partyId, boolean bacs) {
        Map<String, Object> account = jdbcTemplate.queryForMap(
            "SELECT * FROM creditor_accounts WHERE creditor_account_id = ?", accountId);
        assertThat(account).containsEntry("business_unit_id", (int) BUSINESS_UNIT_ID)
            .containsEntry("creditor_account_type", "MN").containsEntry("minor_creditor_party_id", partyId)
            .containsEntry("repayment", true).containsEntry("hold_payout", false)
            .containsEntry("prosecution_service", false).containsEntry("pay_by_bacs", bacs)
            .containsEntry("version_number", 1L).containsEntry("bank_account_type", null)
            .containsEntry("bank_account_number", bacs ? "00000000" : null)
            .containsEntry("bank_sort_code", bacs ? "000000" : null)
            .containsEntry("bank_account_name", bacs ? "Synthetic Payee" : null)
            .containsEntry("bank_account_reference", bacs ? "SyntheticRef" : null);
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM account_number_index
            WHERE business_unit_id = ? AND account_number = ? AND associated_record_type = 'creditor_accounts'
            """, Integer.class, BUSINESS_UNIT_ID, account.get("account_number"))).isOne();
    }

    private void assertTransactions(JsonNode response, long accountId, long repaymentId, String paymentType) {
        JsonNode ids = response.required("creditor_transactions");
        assertThat(ids.size()).isEqualTo(2);
        String query = "SELECT * FROM creditor_transactions WHERE creditor_transaction_id = ?";
        Map<String, Object> credit = jdbcTemplate.queryForMap(query, ids.get(0).longValue());
        Map<String, Object> payment = jdbcTemplate.queryForMap(query, ids.get(1).longValue());
        assertThat(credit).containsEntry("creditor_account_id", accountId)
            .containsEntry("transaction_type", "REPSUS").containsEntry("payment_processed", false)
            .containsEntry("transaction_amount", new BigDecimal("75.00"))
            .containsEntry("associated_record_type", "suspense_transactions")
            .containsEntry("associated_record_id", Long.toString(repaymentId));
        assertThat(payment).containsEntry("creditor_account_id", accountId)
            .containsEntry("transaction_type", paymentType).containsEntry("payment_processed", false)
            .containsEntry("transaction_amount", new BigDecimal("-75.00"))
            .containsEntry("associated_record_type", null).containsEntry("associated_record_id", null);
    }

    private void assertPdplEvent(long creditorId) {
        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        var event = captor.getValue();
        assertThat(event.getBusinessIdentifier()).isEqualTo("Repay Suspense Item to Third Party - Minor Creditor");
        assertThat(event.getCategory()).isEqualTo(PersonalDataProcessingCategory.COLLECTION);
        assertThat(event.getCreatedBy().getType()).isEqualTo(PdplIdentifierType.OPAL_USER_ID);
        assertThat(event.getCreatedBy().getIdentifier()).isEqualTo(userStateStub.getUserState().getUserId().toString());
        assertThat(event.getIpAddress()).isEqualTo("203.0.113.21");
        assertThat(event.getIndividuals()).singleElement().satisfies(individual -> {
            assertThat(individual.getType()).isEqualTo(PdplIdentifierType.MINOR_CREDITOR);
            assertThat(individual.getIdentifier()).isEqualTo(Long.toString(creditorId));
        });
        assertThat(objectMapper.writeValueAsString(event))
            .doesNotContain("Synthetic", "PO10584", "ZZ00 0ZZ", "\"000000\"", "\"00000000\"");
    }
}
