package uk.gov.hmcts.opal.controllers.r1b;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.dto.PdplIdentifierType.DEFENDANT_ACCOUNT;
import static uk.gov.hmcts.opal.dto.PdplIdentifierType.OPAL_USER_ID;
import static uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory.CONSULTATION;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

class DefendantAccountViewPdplLoggingIntegrationTest extends AbstractOpalDefendantsIntegrationTest
    implements Release1BEnabled {

    private static final String HEADER_SUMMARY_URL = "/defendant-accounts/{id}/header-summary";
    private static final long ACCOUNT_WITH_PARENT_GUARDIAN = 990001L;

    @Autowired
    private LoggingService loggingService;

    @BeforeEach
    void setup() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);
    }

    @ParameterizedTest
    @CsvSource({"Defendant, DEFENDANT_ACCOUNT, true", "Defendant, DEFENDANT_ACCOUNT, false",
        "Parent/Guardian, PARENT_GUARDIAN, true", "Parent/Guardian, PARENT_GUARDIAN, false"})
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void emitsOnlyConsultationDetailsForHeaderRead(String debtorType, PdplIdentifierType individualType,
                                                  boolean flagEnabled) throws Exception {
        setWriteOffFlag(flagEnabled);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        Boolean originalEligibility = jdbcTemplate.queryForObject("""
            SELECT allow_writeoffs FROM defendant_accounts WHERE defendant_account_id = ?
            """, Boolean.class, ACCOUNT_WITH_PARENT_GUARDIAN);
        Boolean originalDefendantDebtor = jdbcTemplate.queryForObject("""
            SELECT debtor FROM defendant_account_parties
            WHERE defendant_account_id = ? AND association_type = 'Defendant'
            """, Boolean.class, ACCOUNT_WITH_PARENT_GUARDIAN);

        Logger applicationLogger = (Logger) LoggerFactory.getLogger("opal");
        Level originalLogLevel = applicationLogger.getLevel();
        ListAppender<ILoggingEvent> diagnostics = new ListAppender<>();
        String header;
        diagnostics.start();
        try {
            setStoredEligibility(true);
            setDefendantDebtorFlag(individualType == DEFENDANT_ACCOUNT);
            applicationLogger.setLevel(Level.DEBUG);
            applicationLogger.addAppender(diagnostics);
            header = requestHeader(ACCOUNT_WITH_PARENT_GUARDIAN)
                .andExpect(status().isOk())
                .andExpect(content().contentType(APPLICATION_JSON))
                .andExpect(jsonPath("$.debtor_type").value(debtorType))
                .andReturn().getResponse().getContentAsString();
        } finally {
            applicationLogger.detachAppender(diagnostics);
            applicationLogger.setLevel(originalLogLevel);
            diagnostics.stop();
            assertAll(
                () -> setStoredEligibility(originalEligibility),
                () -> setDefendantDebtorFlag(originalDefendantDebtor));
        }
        JsonNode response = objectMapper.readTree(header);
        assertThat(response.get("defendant_account_id").asString())
            .isEqualTo(Long.toString(ACCOUNT_WITH_PARENT_GUARDIAN));
        JsonNode eligibility = response.path("allow_writeoffs");
        if (flagEnabled) {
            assertThat(eligibility.isBoolean()).isTrue();
            assertThat(eligibility.booleanValue()).isTrue();
        } else {
            assertThat(eligibility.isMissingNode()).isTrue();
        }

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        verifyNoMoreInteractions(loggingService);

        PersonalDataProcessingLogDetails event = captor.getValue();
        assertThat(event.getCategory()).isEqualTo(CONSULTATION);
        assertThat(event.getBusinessIdentifier()).isEqualTo("View Defendant Account");
        assertThat(event.getCreatedBy().getType()).isEqualTo(OPAL_USER_ID);
        assertThat(event.getCreatedBy().getIdentifier()).isEqualTo(userStateStub.getUserState().getUserId().toString());
        assertThat(event.getIndividuals()).singleElement().satisfies(individual -> {
            assertThat(individual.getType()).isEqualTo(individualType);
            assertThat(individual.getIdentifier()).isEqualTo(response.get("defendant_account_id").asString());
        });

        assertThat(objectMapper.writeValueAsString(event))
            .doesNotContain("allow_writeoffs", "allowWriteoffs", "payment_state_summary", "paymentStateSummary",
                header);
        String diagnosticOutput = diagnostics.list.stream().map(ILoggingEvent::getFormattedMessage)
            .collect(Collectors.joining("\n"));
        assertThat(diagnosticOutput)
            .contains(":GET:getDefendantAccountHeaderSummary:", ":getHeaderSummary: Opal mode")
            .doesNotContain("allow_writeoffs", "allowWriteoffs", "payment_state_summary", "paymentStateSummary",
                "GetDefendantAccountHeaderSummary200Response", header);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void doesNotEmitConsultationForOrganisationHeaderRead(boolean flagEnabled) throws Exception {
        setWriteOffFlag(flagEnabled);

        String header = requestHeader(10001L)
            .andExpect(status().isOk())
            .andExpect(content().contentType(APPLICATION_JSON))
            .andExpect(jsonPath("$.party_details.organisation_flag").value(true))
            .andReturn().getResponse().getContentAsString();
        JsonNode eligibility = objectMapper.readTree(header).path("allow_writeoffs");
        assertThat(eligibility.isBoolean()).isEqualTo(flagEnabled);
        assertThat(eligibility.isMissingNode()).isEqualTo(!flagEnabled);
        verifyNoInteractions(loggingService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @JiraStory("PO-10756")
    @JiraEpic("PO-10729")
    void testDefendantAccountViewHeaderSummary_fails(boolean flagEnabled) throws Exception {
        setWriteOffFlag(flagEnabled);
        ResultActions resultActions = requestHeader(77L);

        resultActions.andExpect(status().isServiceUnavailable())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.detail").value("The personal data logging queue is currently unavailable"))
            .andExpect(jsonPath("$.retriable").value(true))
            .andExpect(jsonPath("$.trace").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.stackTrace").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.allow_writeoffs").doesNotHaveJsonPath())
            .andExpect(result -> assertInstanceOf(PdplLoggingException.class, result.getResolvedException()));
        verify(loggingService).personalDataAccessLogAsync(any());
        verifyNoMoreInteractions(loggingService);
    }

    @Test
    @JiraStory("PO-10756")
    @JiraEpic("PO-10729")
    void testDefendantAccountViewAtAGlance_fails() throws Exception {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/77/at-a-glance")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isServiceUnavailable())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
            .andExpect(jsonPath("$.detail").value("The personal data logging queue is currently unavailable"))
            .andExpect(jsonPath("$.retriable").value(true))
            .andExpect(result -> assertInstanceOf(PdplLoggingException.class, result.getResolvedException()));
    }

    @Test
    @JiraStory("PO-10756")
    @JiraEpic("PO-10729")
    void testDefendantAccountViewHeaderSummary_company_noLogging() throws Exception {
        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/10001/header-summary")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk());
        verifyNoInteractions(loggingService);
    }

    @Test
    @JiraStory("PO-10756")
    @JiraEpic("PO-10729")
    void testDefendantAccountViewAtAGlance_company_noLogging() throws Exception {
        ResultActions resultActions = mockMvc.perform(
            get("/defendant-accounts/10001/at-a-glance")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
        );

        resultActions.andExpect(status().isOk());
        verifyNoInteractions(loggingService);
    }

    private void setWriteOffFlag(boolean flagEnabled) {
        doReturn(flagEnabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_WRITE_OFF, RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY, false);
    }

    private void setStoredEligibility(Boolean eligibility) {
        assertThat(jdbcTemplate.update("""
            UPDATE defendant_accounts SET allow_writeoffs = ? WHERE defendant_account_id = ?
            """, eligibility, ACCOUNT_WITH_PARENT_GUARDIAN)).isEqualTo(1);
    }

    private void setDefendantDebtorFlag(Boolean defendantIsDebtor) {
        assertThat(jdbcTemplate.update("""
            UPDATE defendant_account_parties SET debtor = ?
            WHERE defendant_account_id = ? AND association_type = 'Defendant'
            """, defendantIsDebtor, ACCOUNT_WITH_PARENT_GUARDIAN)).isEqualTo(1);
    }

    private ResultActions requestHeader(long accountId) throws Exception {
        return mockMvc.perform(get(HEADER_SUMMARY_URL, accountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
            .accept(APPLICATION_JSON));
    }
}
