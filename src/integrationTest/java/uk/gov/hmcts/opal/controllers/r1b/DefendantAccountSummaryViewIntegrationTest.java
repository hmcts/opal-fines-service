package uk.gov.hmcts.opal.controllers.r1b;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.SEARCH_AND_VIEW_ACCOUNTS;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectEntityNotFound;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectError;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountHeaderViewRepositoryService;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@DisplayName("Defendant Account Summary View Integration Tests")
class DefendantAccountSummaryViewIntegrationTest extends AbstractOpalDefendantsIntegrationTest
    implements Release1BEnabled {

    private static final String HEADER_SUMMARY_URL = "/defendant-accounts/{id}/header-summary";
    private static final long ACCOUNT_ID = 77L;
    private static final short OTHER_BUSINESS_UNIT_ID = 65;
    private static final String ELIGIBILITY_FIELD = "allow_writeoffs";
    private static final String INTERNAL_READ_FAILURE = "Synthetic internal header read failure";

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    @MockitoSpyBean
    private DefendantAccountHeaderViewRepositoryService headerViewRepositoryService;

    @Test
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void returnsWriteOffEligibilityForStoredValues() throws Exception {
        doNothing().when(loggingService).logHeaderSummary(any(), any());
        authorise(OTHER_BUSINESS_UNIT_ID, SEARCH_AND_VIEW_ACCOUNTS);
        assertThat(jdbcTemplate.queryForObject("""
            SELECT data_type FROM information_schema.columns
            WHERE table_schema = 'public' AND table_name = 'v_defendant_accounts_header'
              AND column_name = 'allow_writeoffs'
            """, String.class)).isEqualTo("boolean");

        Boolean originalEligibility = jdbcTemplate.queryForObject("""
            SELECT allow_writeoffs FROM defendant_accounts WHERE defendant_account_id = ?
            """, Boolean.class, ACCOUNT_ID);
        try {
            ObjectNode enabledTrue = headerWithEligibility(true, true);
            ObjectNode enabledFalse = headerWithEligibility(true, false);
            ObjectNode enabledWithDatabaseNull = headerWithEligibility(true, null);
            ObjectNode disabled = headerWithEligibility(false, true);

            assertThat(enabledTrue.has(ELIGIBILITY_FIELD)).isTrue();
            assertThat(enabledFalse.has(ELIGIBILITY_FIELD)).isTrue();
            assertThat(enabledWithDatabaseNull.has(ELIGIBILITY_FIELD)).isTrue();
            assertThat(disabled.has(ELIGIBILITY_FIELD)).isFalse();
            JsonNode trueNode = enabledTrue.remove(ELIGIBILITY_FIELD);
            JsonNode falseNode = enabledFalse.remove(ELIGIBILITY_FIELD);
            JsonNode defaultedNode = enabledWithDatabaseNull.remove(ELIGIBILITY_FIELD);
            assertThat(trueNode.isBoolean()).isTrue();
            assertThat(trueNode.booleanValue()).isTrue();
            assertThat(falseNode.isBoolean()).isTrue();
            assertThat(falseNode.booleanValue()).isFalse();
            assertThat(defaultedNode).isEqualTo(falseNode);
            assertThat(enabledTrue).isEqualTo(disabled);
            assertThat(enabledFalse).isEqualTo(disabled);
            assertThat(enabledWithDatabaseNull).isEqualTo(disabled);
        } finally {
            setStoredEligibility(originalEligibility);
        }
    }

    @Test
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void rejectsPlainTextAcceptHeader() throws Exception {
        assertProblem(requestHeader(ACCOUNT_ID, TEXT_PLAIN_VALUE), HttpStatus.NOT_ACCEPTABLE,
            "The requested media type cannot be produced by the server", "not-acceptable");
        verify(headerViewRepositoryService, never()).getHeaderViewById(ACCOUNT_ID);
        verify(loggingService, never()).logHeaderSummary(any(), any());
    }

    @Test
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void returnsProblemWhenAccountDoesNotExist() throws Exception {
        requestHeader(999999L, APPLICATION_JSON.toString())
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(expectEntityNotFound())
            .andExpect(noStackTraceOrInternalFailure());
    }

    @Test
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void returnsProblemForTranslatedReadTimeout() throws Exception {
        doThrow(new QueryTimeoutException(INTERNAL_READ_FAILURE))
            .when(headerViewRepositoryService).getHeaderViewById(ACCOUNT_ID);

        assertProblem(requestHeader(ACCOUNT_ID, APPLICATION_JSON.toString()), HttpStatus.REQUEST_TIMEOUT,
            "The request did not receive a response from the database within the timeout period", "query-timeout");
    }

    @Test
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void returnsProblemForUnexpectedReadFailure() throws Exception {
        doThrow(new PersistenceException(INTERNAL_READ_FAILURE))
            .when(headerViewRepositoryService).getHeaderViewById(ACCOUNT_ID);

        assertProblem(requestHeader(ACCOUNT_ID, APPLICATION_JSON.toString()), HttpStatus.INTERNAL_SERVER_ERROR,
            "An unexpected error occurred while processing your request", "servlet-error");
    }

    @Test
    @JiraEpic("PO-2332")
    @JiraStory("PO-2334")
    @DisplayName("PO-2334 INT.01 - Get header summary returns has consolidated accounts true")
    @JiraTestKey("PO-8761")
    void int01_getHeaderSummary_returnsHasConsolidatedAccountsTrue() throws Exception {
        doNothing().when(loggingService).logHeaderSummary(any(), any());
        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/990001/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value("990001"))
            .andExpect(jsonPath("$.account_number").value("990001A"))
            .andExpect(jsonPath("$.account_status_reference").exists())
            .andExpect(jsonPath("$.account_type").value("Fine"))
            .andExpect(jsonPath("$.business_unit_summary").exists())
            .andExpect(jsonPath("$.defendant_account_party_id").value("990001"))
            .andExpect(jsonPath("$.is_youth").value(false))
            .andExpect(jsonPath("$.has_consolidated_accounts").value(true))
            .andExpect(jsonPath("$.debtor_type").value("Defendant"))
            .andExpect(jsonPath("$.payment_state_summary").exists())
            .andExpect(jsonPath("$.party_details").exists())
            .andExpect(jsonPath("$.parent_guardian_party_id").value("990002"))
            .andExpect(jsonPath("$.fixed_penalty_ticket_number").value("FPN990001"))
            .andExpect(jsonPath("$.prosecutor_case_reference").value("PCR990001"));
        verify(loggingService).logHeaderSummary(any(), eq(userStateStub.getUserState().getUserId()));
    }

    @Test
    @JiraEpic("PO-2332")
    @JiraStory("PO-2334")
    @DisplayName("PO-2334 INT.02 - Get header summary returns has consolidated accounts false")
    @JiraTestKey("PO-8763")
    void int02_getHeaderSummary_returnsHasConsolidatedAccountsFalse() throws Exception {
        doNothing().when(loggingService).logHeaderSummary(any(), any());

        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/77/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value("77"))
            .andExpect(jsonPath("$.account_number").value("177A"))
            .andExpect(jsonPath("$.account_status_reference").exists())
            .andExpect(jsonPath("$.account_type").value("Fine"))
            .andExpect(jsonPath("$.payment_state_summary").exists())
            .andExpect(jsonPath("$.party_details").exists())
            .andExpect(jsonPath("$.business_unit_summary").exists())
            .andExpect(jsonPath("$.business_unit_summary.business_unit_code").value("NE"))
            .andExpect(jsonPath("$.defendant_account_party_id").value("77"))
            .andExpect(jsonPath("$.is_youth").value(false))
            .andExpect(jsonPath("$.has_consolidated_accounts").value(false))
            .andExpect(jsonPath("$.debtor_type").value("Defendant"))
            .andExpect(jsonPath("$.payment_state_summary").exists())
            .andExpect(jsonPath("$.party_details").exists())
            .andExpect(jsonPath("$.parent_guardian_party_id").isEmpty())
            .andExpect(jsonPath("$.fixed_penalty_ticket_number").value("888"))
            .andExpect(jsonPath("$.prosecutor_case_reference").value("090A"));
        verify(loggingService).logHeaderSummary(any(), eq(userStateStub.getUserState().getUserId()));
    }

    @Test
    @JiraEpic("PO-2630")
    @JiraStory("PO-2969")
    @DisplayName("PO-2969 INT.03 - Get header summary returns TFO originator fields and collection order")
    void int03_getHeaderSummary_returnsTfoOriginatorFieldsAndCollectionOrder() throws Exception {
        doNothing().when(loggingService).logHeaderSummary(any(), any());
        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/77/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.account_number").value("177A"))
            .andExpect(jsonPath("$.originator_type").value("TFO"))
            .andExpect(jsonPath("$.originator_name").value("Kingston-upon-Thames Mags Court"))
            .andExpect(jsonPath("$.collection_order").value(true))
            .andExpect(jsonPath("$.prosecutor_case_reference").value("090A"))
            .andExpect(jsonPath("$.payment_state_summary").exists())
            .andExpect(jsonPath("$.party_details").exists());
        verify(loggingService).logHeaderSummary(any(), eq(userStateStub.getUserState().getUserId()));
    }

    @Test
    @JiraEpic("PO-2630")
    @JiraStory("PO-2969")
    @DisplayName("PO-2969 INT.04 - Get header summary returns NEW originator fields and collection order")
    void int04_getHeaderSummary_returnsNewOriginatorFieldsAndCollectionOrder() throws Exception {
        doNothing().when(loggingService).logHeaderSummary(any(), any());
        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/990001/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value("990001"))
            .andExpect(jsonPath("$.originator_type").value("NEW"))
            .andExpect(jsonPath("$.originator_name").value("Header Summary New Originator"))
            .andExpect(jsonPath("$.collection_order").value(false))
            .andExpect(jsonPath("$.has_consolidated_accounts").value(true));
        verify(loggingService).logHeaderSummary(any(), eq(userStateStub.getUserState().getUserId()));
    }

    @Test
    @JiraEpic("PO-2630")
    @JiraStory("PO-2969")
    @DisplayName("PO-2969 INT.05 - Get header summary returns FP originator fields and collection order")
    void int05_getHeaderSummary_returnsFpOriginatorFieldsAndCollectionOrder() throws Exception {

        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/10001/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value("10001"))
            .andExpect(jsonPath("$.originator_type").value("FP"))
            .andExpect(jsonPath("$.originator_name").value("Brentwood Mags Court"))
            .andExpect(jsonPath("$.collection_order").value(true))
            .andExpect(jsonPath("$.party_details.organisation_flag").value(true));
    }

    @Test
    @JiraEpic("PO-2332")
    @JiraStory("PO-2334")
    @DisplayName("PO-2629 INT.08 - Get defendant account header summary returns forbidden response")
    @JiraTestKey("PO-8762")
    void int08_getDefendantAccountHeaderSummary_returnsForbiddenResponse() throws Exception {
        userStateStub.setupWithNoPermissions();

        ResultActions resultActions = requestHeader(ACCOUNT_ID, APPLICATION_JSON.toString());

        assertProblem(resultActions, HttpStatus.FORBIDDEN,
            "You do not have permission to access this resource", "forbidden");
        assertThat(resultActions.andReturn().getResolvedException()).isInstanceOf(PermissionNotAllowedException.class);
        verify(headerViewRepositoryService, never()).getHeaderViewById(ACCOUNT_ID);
    }

    private ObjectNode headerWithEligibility(boolean flagEnabled, Boolean storedEligibility) throws Exception {
        setStoredEligibility(storedEligibility);
        doReturn(flagEnabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_WRITE_OFF, RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY, false);

        String body = requestHeader(ACCOUNT_ID, APPLICATION_JSON.toString())
            .andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
            .andExpect(jsonPath("$.defendant_account_id").value("77"))
            .andExpect(jsonPath("$.account_number").value("177A"))
            .andExpect(jsonPath("$.business_unit_summary.business_unit_id").value(78))
            .andExpect(jsonPath("$.defendant_account_party_id").value("77"))
            .andExpect(jsonPath("$.account_type").value("Fine"))
            .andExpect(jsonPath("$.collection_order").value(true))
            .andExpect(jsonPath("$.account_status_reference").isMap())
            .andExpect(jsonPath("$.business_unit_summary").isMap())
            .andExpect(jsonPath("$.payment_state_summary").isMap())
            .andExpect(jsonPath("$.party_details").isMap())
            .andReturn().getResponse().getContentAsString();
        return (ObjectNode) objectMapper.readTree(body);
    }

    private void setStoredEligibility(Boolean eligibility) {
        assertThat(jdbcTemplate.update("""
            UPDATE defendant_accounts SET allow_writeoffs = ? WHERE defendant_account_id = ?
            """, eligibility, ACCOUNT_ID)).isEqualTo(1);
    }

    private ResultActions requestHeader(long accountId, String accept) throws Exception {
        return mockMvc.perform(get(HEADER_SUMMARY_URL, accountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
            .accept(accept));
    }

    private void assertProblem(ResultActions result, HttpStatus expectedStatus, String detail, String type)
        throws Exception {
        result.andExpect(status().is(expectedStatus.value()))
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(expectError(expectedStatus, expectedStatus.getReasonPhrase(), detail,
                "https://hmcts.gov.uk/problems/" + type))
            .andExpect(noStackTraceOrInternalFailure());
    }

    private ResultMatcher noStackTraceOrInternalFailure() {
        return result -> assertThat(result.getResponse().getContentAsString())
            .doesNotContain("\"trace\"", "\"stackTrace\"", INTERNAL_READ_FAILURE);
    }
}
