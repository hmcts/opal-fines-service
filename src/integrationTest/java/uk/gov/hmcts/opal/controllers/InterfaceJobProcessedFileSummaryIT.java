package uk.gov.hmcts.opal.controllers;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;

import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.logging.LogUtil;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.entity.InterfaceJobEntity;
import uk.gov.hmcts.opal.entity.InterfaceJobProcessedFileSummaryEntity;
import uk.gov.hmcts.opal.entity.InterfaceJobStatus;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.TillStatusEnum;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.repository.InterfaceFileRepository;
import uk.gov.hmcts.opal.repository.InterfaceJobRepository;
import uk.gov.hmcts.opal.repository.InterfaceJobsProcessedFileSummaryRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration"})
@DisplayName("Interface Job Processed File Summary Controller Integration Tests")
@Sql(scripts = "classpath:db/insertData/insert_into_interface_job_processed_file_summary.sql",
     executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_interface_job_processed_file_summary.sql",
     executionPhase = AFTER_TEST_METHOD)
class InterfaceJobProcessedFileSummaryIT extends AbstractIntegrationTest {

    private static final Long INTERFACE_JOB_ID = 257601L;
    private static final Long IGNORED_INTERFACE_JOB_ID = 257602L;
    private static final Long INTERFACE_FILE_ID = 257611L;
    private static final Long IGNORED_INTERFACE_FILE_ID = 257612L;
    private static final Long SUMMARY_MISSING_INTERFACE_JOB_ID = 257603L;
    private static final Long TILL_ID = 257621L;
    private static final long UNKNOWN_INTERFACE_JOB_ID = 257699L;
    private static final Short BUSINESS_UNIT_ID = 2576;
    private static final String URL = "/interface-jobs/" + INTERFACE_JOB_ID + "/processed-file-summary";
    private static final String IGNORED_URL = "/interface-jobs/" + IGNORED_INTERFACE_JOB_ID
        + "/processed-file-summary";
    private static final int MESSAGE_GROUP_RESPONSE_FIELD_COUNT = 2;
    private static final int MESSAGE_RESPONSE_FIELD_COUNT = 3;
    private static final Instant PDPO_LOGGED_AT = Instant.parse("2026-08-26T12:00:00Z");
    private static final String REQUEST_IP_ADDRESS = "192.0.2.10";

    @MockitoBean
    private UserStateService userStateService;

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    @MockitoBean
    private LoggingService loggingService;

    @MockitoBean
    private Clock clock;

    private final InterfaceFileRepository interfaceFileRepository;

    private final TillRepository tillRepository;

    private final InterfaceJobRepository interfaceJobRepository;

    private final InterfaceJobsProcessedFileSummaryRepository summaryViewRepository;

    @Autowired
    InterfaceJobProcessedFileSummaryIT(TillRepository tillRepository, InterfaceJobRepository interfaceJobRepository,
                                       InterfaceJobsProcessedFileSummaryRepository summaryViewRepository,
                                       InterfaceFileRepository interfaceFileRepository) {

        this.interfaceFileRepository = interfaceFileRepository;
        this.tillRepository = tillRepository;
        this.interfaceJobRepository = interfaceJobRepository;
        this.summaryViewRepository = summaryViewRepository;
    }

    @BeforeEach
    void setUpTestDoubles() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
        when(clock.instant()).thenReturn(PDPO_LOGGED_AT);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Test
    @DisplayName("PO-11388 INT.01/INT.04/INT.06 - returns the permitted processed file summary")
    @JiraStory("PO-2576")
    @JiraStory("PO-11388")
    @JiraEpic("PO-11360")
    void returnsPermittedProcessedFileSummary() throws Exception {

        // Arrange
        stubPermittedOpalUser();
        assertEquals(TILL_ID, summaryViewRepository.findAllByInterfaceJobIdOrderByInterfaceFileIdAsc(INTERFACE_JOB_ID)
            .getFirst().getTillId());

        // Act & Assert
        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(result -> assertGet200JsonResponseMatchesBundledSpec(
                objectMapper.readTree(result.getResponse().getContentAsString()),
                "/interface-jobs/{id}/processed-file-summary"))
            .andExpect(jsonPath("$.file_name").value("processed-summary.dat"))
            .andExpect(jsonPath("$.source").value("NATWEST"))
            .andExpect(jsonPath("$.business_unit_name").value("Processed Summary BU"))
            .andExpect(jsonPath("$.till_number").isNumber())
            .andExpect(jsonPath("$.till_number").value(901))
            .andExpect(jsonPath("$.total_amount").value(123.45))
            .andExpect(jsonPath("$.total_records").value(3))
            .andExpect(jsonPath("$.total_errors").value(1))
            .andExpect(jsonPath("$.interface_messages", hasSize(2)))
            .andExpect(jsonPath("$.interface_messages[0].message_text").value("records_read"))
            .andExpect(jsonPath("$.interface_messages[0]", aMapWithSize(MESSAGE_GROUP_RESPONSE_FIELD_COUNT)))
            .andExpect(jsonPath("$.interface_messages[0].messages", hasSize(2)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0]", aMapWithSize(MESSAGE_RESPONSE_FIELD_COUNT)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].interface_messages_id").value(257631))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.count").value(3))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data", aMapWithSize(3)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.value").value(123.45))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.court_amount").value(12.34))
            .andExpect(jsonPath("$.interface_messages[0].messages[1].interface_messages_id").value(257633))
            .andExpect(jsonPath("$.interface_messages[0].messages[1].message_data.count").value(4))
            .andExpect(jsonPath("$.interface_messages[1].message_text").value("records_rejected"))
            .andExpect(jsonPath("$.interface_messages[1].messages", hasSize(1)));

        assertEquals(0, new BigDecimal("12345").compareTo(
            interfaceFileRepository.findById(INTERFACE_FILE_ID).orElseThrow().getTotalAmount()));
    }

    @ParameterizedTest
    @EnumSource(value = TillStatusEnum.class, names = {"Created", "Processing", "Failed"})
    @DisplayName("PO-11406 - returns the summary before till allocation completes without changing the till")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void returnsSummaryBeforeAllocationWithoutChangingTill(TillStatusEnum tillStatus) throws Exception {
        stubPermittedOpalUser();
        TillEntity before = setTillStatus(tillStatus);

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.file_name").value("processed-summary.dat"))
            .andExpect(jsonPath("$.interface_messages", hasSize(2)));

        TillEntity after = tillRepository.findById(TILL_ID).orElseThrow();
        assertEquals(before.getStatus(), after.getStatus());
        assertEquals(before.getTotalAmount(), after.getTotalAmount());
        assertEquals(before.getPaymentsCount(), after.getPaymentsCount());
        assertEquals(before.getCreatedDate(), after.getCreatedDate());
        assertEquals(InterfaceJobStatus.COMPLETED,
            interfaceJobRepository.findById(INTERFACE_JOB_ID).orElseThrow().getStatus());
        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-11857")
    @JiraEpic("PO-2355")
    void ignoredSummaryLoggingRejectionFollowsPdplFlag(boolean enabled) throws Exception {
        stubPermittedOpalUser();
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        ResultActions result = mockMvc.perform(get(IGNORED_URL).accept(MediaType.APPLICATION_JSON));
        if (enabled) {
            result.andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.file_name").doesNotExist())
                .andExpect(mvcResult -> assertInstanceOf(PdplLoggingException.class,
                    mvcResult.getResolvedException()));
        } else {
            result.andExpect(status().isOk())
                .andExpect(jsonPath("$.file_name").value("ignored-summary.dat"));
        }

        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-11406 - makes a previously available summary unavailable once the till is allocated")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void hidesSummaryAfterTillIsAllocated() throws Exception {
        stubPermittedOpalUser();

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.file_name").value("processed-summary.dat"));

        setTillStatus(TillStatusEnum.Allocated);

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(header().exists("operation_id"))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"))
            .andExpect(jsonPath("$.file_name").doesNotExist())
            .andExpect(jsonPath("$.total_amount").doesNotExist())
            .andExpect(jsonPath("$.interface_messages").doesNotExist());

        assertEquals(TillStatusEnum.Allocated, tillRepository.findById(TILL_ID).orElseThrow().getStatus());
        verify(loggingService, times(1)).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-11406 - rejects an allocated till summary without logging a consultation")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void rejectsAllocatedTillWithoutLoggingConsultation() throws Exception {
        stubPermittedOpalUser();
        setTillStatus(TillStatusEnum.Allocated);

        assertNotFound(URL);
    }

    @Test
    @DisplayName("PO-11406 - rejects a completed summary without a till or logging a consultation")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void rejectsCompletedSummaryWithoutTill() throws Exception {
        InterfaceJobEntity job = interfaceJobRepository.findById(IGNORED_INTERFACE_JOB_ID).orElseThrow();
        job.setStatus(InterfaceJobStatus.COMPLETED);
        interfaceJobRepository.saveAndFlush(job);
        List<InterfaceJobProcessedFileSummaryEntity> summaries = summaryViewRepository
            .findAllByInterfaceJobIdOrderByInterfaceFileIdAsc(IGNORED_INTERFACE_JOB_ID);
        assertEquals(1, summaries.size());
        assertNull(summaries.getFirst().getTillId());
        stubPermittedOpalUser();

        assertNotFound(IGNORED_URL);
    }

    @Test
    @DisplayName("PO-11406 - checks business-unit permission before allocated till eligibility")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void rejectsAllocatedTillWithoutPermission() throws Exception {
        setTillStatus(TillStatusEnum.Allocated);
        when(userStateService.getPermittedBusinessUnitIds(
            List.of(BUSINESS_UNIT_ID), FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS)).thenReturn(List.of());

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-2576 PDPO INT.01/INT.02 - logs the payer consultation with mapped details")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void logsPayerConsultationWithMappedDetails() throws Exception {

        // Arrange
        stubPermittedOpalUser();
        try (MockedStatic<LogUtil> logUtil = Mockito.mockStatic(LogUtil.class)) {
            logUtil.when(LogUtil::getIpAddress).thenReturn(REQUEST_IP_ADDRESS);

            // Act & Assert
            mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        }

        // Assert
        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        PersonalDataProcessingLogDetails details = captor.getValue();

        assertEquals("View File Processing Summary", details.getBusinessIdentifier());
        assertEquals("Consultation", details.getCategory().getJsonValue());
        assertEquals("1", details.getCreatedBy().getIdentifier());
        assertEquals("OPAL_USER_ID", details.getCreatedBy().getType().getType());
        assertEquals("PAYER", details.getIndividuals().getFirst().getType().getType());
        assertNull(details.getRecipient());
        assertEquals(REQUEST_IP_ADDRESS, details.getIpAddress());
        assertEquals(PDPO_LOGGED_AT.atOffset(ZoneOffset.UTC), details.getCreatedAt());
    }

    @Test
    @DisplayName("PO-2576 INT.02 - rejects a user without business-unit permission")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void rejectsUserWithoutBusinessUnitPermission() throws Exception {

        when(userStateService.getPermittedBusinessUnitIds(
            List.of(BUSINESS_UNIT_ID), FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS)).thenReturn(List.of());

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @DisplayName("PO-2576 INT.03 - returns not found for an unknown interface job")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void returnsNotFoundForUnknownInterfaceJob() throws Exception {

        assertNotFound("/interface-jobs/" + UNKNOWN_INTERFACE_JOB_ID + "/processed-file-summary");
    }

    @ParameterizedTest
    @EnumSource(value = InterfaceJobStatus.class, names = {"CREATED", "PROCESSING", "FAILED"})
    @DisplayName("PO-11406 - keeps unprocessed and failed interface jobs unavailable")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void rejectsJobsWithoutProcessedSummary(InterfaceJobStatus jobStatus) throws Exception {
        var job = interfaceJobRepository.findById(INTERFACE_JOB_ID).orElseThrow();
        job.setStatus(jobStatus);
        interfaceJobRepository.saveAndFlush(job);

        assertNotFound(URL);
    }

    @Test
    @DisplayName("PO-2576 INT.03 - returns not found when an interface job has no processed file summary")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void returnsNotFoundWhenInterfaceJobHasNoProcessedFileSummary() throws Exception {

        assertNotFound("/interface-jobs/" + SUMMARY_MISSING_INTERFACE_JOB_ID + "/processed-file-summary");
    }

    @Test
    @DisplayName("PO-2576 PDPO INT.03 - rejects a caller without an OPAL user identity")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void rejectsCallerWithoutOpalUserIdentity() throws Exception {

        when(userStateService.getPermittedBusinessUnitIds(
            List.of(BUSINESS_UNIT_ID), FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS))
            .thenReturn(List.of(BUSINESS_UNIT_ID));
        when(userStateService.getUserStateFromSecurityContext())
            .thenThrow(new AccessDeniedException("Unexpected token type"));

        mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-2576 INT.08; PDPO INT.04 - repeated requests return the same summary and log independently")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void repeatedRequestsAreIdempotentAndLoggedIndependently() throws Exception {

        stubPermittedOpalUser();

        MvcResult firstResult = mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andReturn();

        MvcResult secondResult = mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andReturn();

        assertEquals(firstResult.getResponse().getContentAsString(), secondResult.getResponse().getContentAsString());
        verify(loggingService, times(2)).personalDataAccessLogAsync(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-11857")
    @JiraEpic("PO-2355")
    void completedSummaryLoggingExceptionFollowsPdplFlag(boolean enabled) throws Exception {
        stubPermittedOpalUser();
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
        when(loggingService.personalDataAccessLogAsync(any()))
            .thenThrow(new IllegalStateException("Logging unavailable"));

        ResultActions result = mockMvc.perform(get(URL).accept(MediaType.APPLICATION_JSON));
        if (enabled) {
            result.andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.file_name").doesNotExist())
                .andExpect(mvcResult -> assertInstanceOf(PdplLoggingException.class,
                    mvcResult.getResolvedException()));
        } else {
            result.andExpect(status().isOk())
                .andExpect(jsonPath("$.file_name").value("processed-summary.dat"));
        }

        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-11406 - returns a permitted ignored file summary without a till")
    @JiraStory("PO-2576")
    @JiraStory("PO-11388")
    @JiraStory("PO-11406")
    @JiraEpic("PO-2468")
    void returnsPermittedIgnoredFileSummaryWithoutTill() throws Exception {

        stubPermittedOpalUser();
        assertEquals(InterfaceJobStatus.IGNORED,
            interfaceJobRepository.findById(IGNORED_INTERFACE_JOB_ID).orElseThrow().getStatus());
        assertEquals(0L, tillRepository.countByInterfaceFile_InterfaceFileIdIn(
            List.of(IGNORED_INTERFACE_FILE_ID)));
        List<InterfaceJobProcessedFileSummaryEntity> summaries = summaryViewRepository
            .findAllByInterfaceJobIdOrderByInterfaceFileIdAsc(IGNORED_INTERFACE_JOB_ID);
        assertEquals(1, summaries.size());
        assertNull(summaries.getFirst().getTillId());

        mockMvc.perform(get(IGNORED_URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(result -> assertGet200JsonResponseMatchesBundledSpec(
                objectMapper.readTree(result.getResponse().getContentAsString()),
                "/interface-jobs/{id}/processed-file-summary"))
            .andExpect(jsonPath("$.file_name").value("ignored-summary.dat"))
            .andExpect(jsonPath("$.source").value("NATWEST"))
            .andExpect(jsonPath("$.till_number").doesNotExist())
            .andExpect(jsonPath("$.business_unit_name").value("Processed Summary BU"))
            .andExpect(jsonPath("$.total_amount").value(50.00))
            .andExpect(jsonPath("$.total_records").value(2))
            .andExpect(jsonPath("$.total_errors").value(1))
            .andExpect(jsonPath("$.interface_messages", hasSize(1)))
            .andExpect(jsonPath("$.interface_messages[0]", aMapWithSize(MESSAGE_GROUP_RESPONSE_FIELD_COUNT)))
            .andExpect(jsonPath("$.interface_messages[0].message_text").value("records_ignored"))
            .andExpect(jsonPath("$.interface_messages[0].messages", hasSize(1)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0]", aMapWithSize(MESSAGE_RESPONSE_FIELD_COUNT)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].interface_messages_id").value(257634))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_type").value("Exception"))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data", aMapWithSize(3)))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.count").value(2))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.value").value(50.00))
            .andExpect(jsonPath("$.interface_messages[0].messages[0].message_data.court_amount").value(5.67));

        assertEquals(0, new BigDecimal("5000").compareTo(
            interfaceFileRepository.findById(IGNORED_INTERFACE_FILE_ID).orElseThrow().getTotalAmount()));

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        assertEquals("View File Processing Summary", captor.getValue().getBusinessIdentifier());
        assertEquals("257634", captor.getValue().getIndividuals().getFirst().getIdentifier());
        assertEquals(InterfaceJobStatus.IGNORED,
            interfaceJobRepository.findById(IGNORED_INTERFACE_JOB_ID).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("PO-2576 INT.02 - rejects an ignored file when its interface job BU is not permitted")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void rejectsIgnoredFileWithoutInterfaceJobBusinessUnitPermission() throws Exception {

        when(userStateService.getPermittedBusinessUnitIds(
            List.of(BUSINESS_UNIT_ID), FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS)).thenReturn(List.of());

        mockMvc.perform(get(IGNORED_URL).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    private void stubPermittedOpalUser() {
        when(userStateService.getPermittedBusinessUnitIds(
            List.of(BUSINESS_UNIT_ID), FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS))
            .thenReturn(List.of(BUSINESS_UNIT_ID));
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(UserStateV2.builder()
            .userId(1L)
            .username("test-user")
            .name("Test User")
            .build());
    }

    private TillEntity setTillStatus(TillStatusEnum status) {
        TillEntity till = tillRepository.findById(TILL_ID).orElseThrow();
        till.setStatus(status);
        return tillRepository.saveAndFlush(till);
    }

    private void assertNotFound(String url) throws Exception {
        mockMvc.perform(get(url).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(header().exists("operation_id"))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"))
            .andExpect(jsonPath("$.file_name").doesNotExist())
            .andExpect(jsonPath("$.total_amount").doesNotExist())
            .andExpect(jsonPath("$.interface_messages").doesNotExist());

        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }
}
