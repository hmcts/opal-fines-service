package uk.gov.hmcts.opal.service.opal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.common.logging.LogUtil;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.config.ObjectMapperConfiguration;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.service.opal.DraftAccountPdplLoggingService.Action;

@ExtendWith(MockitoExtension.class)
class DraftAccountPdplLoggingServiceTest {

    private static final long TEST_USER_ID = 999L;
    private static final String TEST_USER_ID_STR = Long.toString(TEST_USER_ID);

    @Mock
    private LoggingService loggingService;

    @Mock
    private FeatureToggleApi featureToggleApi;

    private DraftAccountPdplLoggingService serviceWithNow(OffsetDateTime now) {
        Clock fixedClock = Clock.fixed(now.toInstant(), ZoneOffset.UTC);
        return new DraftAccountPdplLoggingService(loggingService, fixedClock,
            new PdplMessageBatcher(new ObjectMapperConfiguration().snakeCaseObjectMapper(), 262144, 65536, "PDPO"),
            featureToggleApi);
    }

    @Test
    void listConsultationDoesNotIgnoreQueueFailure() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);
        DraftAccountPdplLoggingService service = serviceWithNow(OffsetDateTime.parse("2026-11-17T12:00:00Z"));
        DraftAccountEntity entity = makeEntity(1L, "user", "{\"defendant_type\":\"adultOrYouthOnly\"}");

        assertThrows(PdplLoggingException.class, () -> service.logForMultipleGets(List.of(entity), Action.GET,
            UserState.builder().userId(TEST_USER_ID).build()));
        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @Test
    void pdplForDraftAccount_rejectsUnknownDefendantType() {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1A_1_3, RELEASE_1A_1_3_ENABLED_PROPERTY, false)).thenReturn(true);
        DraftAccountEntity entity = makeEntity(1L, "user", "{\"defendant_type\":\"weirdType\"}");
        DraftAccountPdplLoggingService service = serviceWithNow(OffsetDateTime.parse("2026-11-17T12:00:00Z"));

        assertThrows(PdplLoggingException.class, () -> service.pdplForDraftAccount(entity, Action.GET,
            UserState.builder().userId(TEST_USER_ID).build()));
        verify(loggingService, times(0)).personalDataAccessLogAsync(any());
    }

    @Test
    void pdplForDraftAccount_logsWarningForUnknownTypeWhenReleaseFlagIsDisabled() {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1A_1_3, RELEASE_1A_1_3_ENABLED_PROPERTY, false)).thenReturn(false);
        DraftAccountEntity entity = makeEntity(1L, "user", "{\"defendant_type\":\"weirdType\"}");
        DraftAccountPdplLoggingService service = serviceWithNow(OffsetDateTime.parse("2026-11-17T12:00:00Z"));
        Logger logger = (Logger) LoggerFactory.getLogger("opal.pdplLoggingService");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            service.pdplForDraftAccount(entity, Action.GET, UserState.builder().userId(TEST_USER_ID).build());
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
            .containsExactly("Unknown defendant_type 'weirdType', skipping defendant/pg logs");
        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    private DraftAccountEntity makeEntity(Long draftId, String submittedBy, String accountJson) {
        return DraftAccountEntity.builder()
            .draftAccountId(draftId)
            .submittedBy(submittedBy)
            .account(accountJson)
            .build();
    }

    private List<PersonalDataProcessingLogDetails> runAndCapturePdpl(
        DraftAccountEntity entity,
        Action action,
        String expectedIp,
        OffsetDateTime expectedNow,
        int expectedCalls
    ) {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        // Always return a non-null UserState so production code does not NPE.
        UserState userState = Mockito.mock(UserState.class);
        when(userState.getUserId()).thenReturn(TEST_USER_ID);

        DraftAccountPdplLoggingService svc = serviceWithNow(expectedNow);

        try (MockedStatic<LogUtil> logUtilMock = Mockito.mockStatic(LogUtil.class)) {
            logUtilMock.when(LogUtil::getIpAddress).thenReturn(expectedIp);
            svc.pdplForDraftAccount(entity, action, userState);
        }

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);

        verify(loggingService, times(expectedCalls)).personalDataAccessLogAsync(captor.capture());

        return captor.getAllValues();
    }

    private List<PersonalDataProcessingLogDetails> runAndCapturePdplForMultipleGets(
        List<DraftAccountEntity> entities,
        Action action,
        String expectedIp,
        OffsetDateTime expectedNow,
        int expectedCalls
    ) {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        UserState userState = Mockito.mock(UserState.class);
        when(userState.getUserId()).thenReturn(TEST_USER_ID);

        DraftAccountPdplLoggingService svc = serviceWithNow(expectedNow);

        try (MockedStatic<LogUtil> logUtilMock = Mockito.mockStatic(LogUtil.class)) {
            logUtilMock.when(LogUtil::getIpAddress).thenReturn(expectedIp);
            svc.logForMultipleGets(entities, action, userState);
        }

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);

        verify(loggingService, times(expectedCalls)).personalDataAccessLogAsync(captor.capture());

        return captor.getAllValues();
    }

    private void assertPdplCommon(
        PersonalDataProcessingLogDetails pdpl,
        String expectedBusinessIdentifier,
        PersonalDataProcessingCategory expectedCategory,
        String expectedIp,
        OffsetDateTime expectedNow,
        String expectedCreatedByIdentifier,
        String expectedIndividualIdentifier
    ) {
        assertEquals(expectedBusinessIdentifier, pdpl.getBusinessIdentifier());
        assertEquals(expectedCategory, pdpl.getCategory());
        assertEquals(expectedIp, pdpl.getIpAddress());
        assertEquals(expectedNow, pdpl.getCreatedAt());
        assertThat(pdpl.getRecipient()).isNull();

        // production code always sets createdBy from UserState, so assert it exists and matches expected
        assertThat(pdpl.getCreatedBy()).isNotNull();
        assertEquals(expectedCreatedByIdentifier, pdpl.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, pdpl.getCreatedBy().getType());

        List<ParticipantIdentifier> individuals = pdpl.getIndividuals();
        assertThat(individuals).hasSize(1);
        ParticipantIdentifier ind = individuals.getFirst();
        assertEquals(expectedIndividualIdentifier, ind.getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, ind.getType());
    }

    @Test
    @DisplayName("Submit - Defendant: full payload asserted")
    void submitDefendant_fullPayload() {
        Long draftId = 11111111L;
        String submittedBy = "opal-user-99";
        DraftAccountEntity entity = makeEntity(draftId, submittedBy, """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id": 1,
              "offences": []
            }
            """);

        String expectedIp = "192.0.2.33";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2023-01-02T03:04:05Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.SUBMIT, expectedIp, expectedNow, 1);

        PersonalDataProcessingLogDetails details = calls.getFirst();

        assertPdplCommon(details,
            "Submit Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            draftId.toString());
    }

    @Test
    @DisplayName("Submit - Parent/Guardian and Defendant: asserted order and payloads")
    void submitPg_thenDefendant_fullPayloads() {
        DraftAccountEntity entity = makeEntity(33L, "user-pg", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "originator_name":"LJS",
              "originator_id":4,
              "offences": []
            }
            """);

        String expectedIp = "203.0.113.5";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-04-04T04:04:04Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.SUBMIT, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails first = calls.get(0);
        assertPdplCommon(first,
            "Submit Draft Account - Parent or Guardian",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "33");

        PersonalDataProcessingLogDetails second = calls.get(1);
        assertPdplCommon(second,
            "Submit Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "33");
    }

    @Test
    @DisplayName("Submit - Minor Creditor present -> logs Defendant then Minor Creditor; both payloads asserted")
    void submitDefendantAndMinor_fullPayloads() {
        DraftAccountEntity entity = makeEntity(22L, "user-min", """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id":3,
              "offences": [
                {
                  "impositions": [
                    {
                      "minor_creditor": {
                        "company_flag": false,
                        "surname": "Minor",
                        "forenames": "Alice"
                      }
                    }
                  ]
                }
              ]
            }
            """);

        String expectedIp = "192.0.2.1";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-03-03T03:03:03Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.SUBMIT, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails defendantDetails = calls.get(0);
        assertPdplCommon(defendantDetails,
            "Submit Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "22");

        PersonalDataProcessingLogDetails minorDetails = calls.get(1);
        assertPdplCommon(minorDetails,
            "Submit Draft Account - Minor Creditor",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "22");
    }

    @Test
    @DisplayName("Re-submit - Defendant: full payload asserted")
    void resubmitDefendant_fullPayload() {
        Long draftId = 12121212L;
        String submittedBy = "opal-user-resubmit";
        DraftAccountEntity entity = makeEntity(draftId, submittedBy, """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id": 2,
              "offences": []
            }
            """);

        String expectedIp = "198.51.100.7";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2024-06-06T06:06:06Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.RESUBMIT, expectedIp, expectedNow, 1);

        PersonalDataProcessingLogDetails details = calls.getFirst();

        assertPdplCommon(details,
            "Re-submit Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            draftId.toString());
    }

    @Test
    @DisplayName("Re-submit - Parent/Guardian and Defendant: asserted order and payloads")
    void resubmitPg_thenDefendant_fullPayloads() {
        DraftAccountEntity entity = makeEntity(44L, "user-resubmit-pg", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "originator_name":"LJS",
              "originator_id":5,
              "offences": []
            }
            """);

        String expectedIp = "203.0.113.9";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2024-12-12T12:12:12Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.RESUBMIT, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails first = calls.get(0);
        assertPdplCommon(first,
            "Re-submit Draft Account - Parent or Guardian",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "44");

        PersonalDataProcessingLogDetails second = calls.get(1);
        assertPdplCommon(second,
            "Re-submit Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "44");
    }

    @Test
    @DisplayName("Update - Defendant: full payload asserted")
    void replaceDefendant_fullPayload() {
        Long draftId = 55555555L;
        String submittedBy = "opal-user-replace";
        DraftAccountEntity entity = makeEntity(draftId, submittedBy, """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id": 7,
              "offences": []
            }
            """);

        String expectedIp = "198.51.100.9";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-01-01T01:01:01Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.REPLACE, expectedIp, expectedNow, 1);

        PersonalDataProcessingLogDetails details = calls.getFirst();

        assertPdplCommon(details,
            "Update Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            draftId.toString());
    }

    @Test
    @DisplayName("Update - Parent/Guardian and Defendant: asserted order and payloads")
    void replacePg_thenDefendant_fullPayloads() {
        DraftAccountEntity entity = makeEntity(66L, "user-replace-pg", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "originator_name":"LJS",
              "originator_id":8,
              "offences": []
            }
            """);

        String expectedIp = "203.0.113.11";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-02-02T02:02:02Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.REPLACE, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails first = calls.get(0);
        assertPdplCommon(first,
            "Update Draft Account - Parent or Guardian",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "66");

        PersonalDataProcessingLogDetails second = calls.get(1);
        assertPdplCommon(second,
            "Update Draft Account - Defendant",
            PersonalDataProcessingCategory.COLLECTION,
            expectedIp,
            expectedNow,
            TEST_USER_ID_STR,
            "66");
    }

    @Test
    @DisplayName("Get - Defendant: full payload asserted")
    void getDefendant_fullPayload() {
        Long draftId = 77777777L;
        String submittedBy = "opal-user-get";
        DraftAccountEntity entity = makeEntity(draftId, submittedBy, """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id": 9,
              "offences": []
            }
            """);

        String expectedIp = "198.51.100.77";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-05-05T05:05:05Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.GET, expectedIp, expectedNow, 1);

        PersonalDataProcessingLogDetails details = calls.getFirst();

        // updated: createdBy now expected to be present and equal to TEST_USER_ID_STR
        assertPdplCommon(details,
            "Get Draft Account - Defendant",
            PersonalDataProcessingCategory.CONSULTATION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            draftId.toString());
    }

    @Test
    @DisplayName("Get - Parent/Guardian and Defendant: asserted order and payloads")
    void getPg_thenDefendant_fullPayloads() {
        DraftAccountEntity entity = makeEntity(88L, "user-get-pg", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "originator_name":"LJS",
              "originator_id":10,
              "offences": []
            }
            """);

        String expectedIp = "203.0.113.21";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-06-06T06:06:06Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.GET, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails first = calls.get(0);
        assertPdplCommon(first,
            "Get Draft Account - Parent or Guardian",
            PersonalDataProcessingCategory.CONSULTATION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            "88");

        PersonalDataProcessingLogDetails second = calls.get(1);
        assertPdplCommon(second,
            "Get Draft Account - Defendant",
            PersonalDataProcessingCategory.CONSULTATION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            "88");
    }

    @Test
    @DisplayName("Get - Minor Creditor present -> logs Defendant then Minor Creditor; both payloads asserted")
    void getDefendantAndMinor_fullPayloads() {
        DraftAccountEntity entity = makeEntity(99L, "user-get-min", """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "originator_name":"LJS",
              "originator_id":11,
              "offences": [
                {
                  "impositions": [
                    {
                      "minor_creditor": {
                        "company_flag": false,
                        "surname": "Minor",
                        "forenames": "Bob"
                      }
                    }
                  ]
                }
              ]
            }
            """);

        String expectedIp = "192.0.2.99";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-07-07T07:07:07Z");

        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdpl(entity, Action.GET, expectedIp, expectedNow, 2);

        PersonalDataProcessingLogDetails defendantDetails = calls.get(0);
        assertPdplCommon(defendantDetails,
            "Get Draft Account - Defendant",
            PersonalDataProcessingCategory.CONSULTATION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            "99");

        PersonalDataProcessingLogDetails minorDetails = calls.get(1);
        assertPdplCommon(minorDetails,
            "Get Draft Account - Minor Creditor",
            PersonalDataProcessingCategory.CONSULTATION,
            expectedIp,
            expectedNow,
            /* createdBy */ TEST_USER_ID_STR,
            "99");
    }

    // ------------------------------
    // New tests to exercise logForMultipleGets
    // ------------------------------

    @Test
    @DisplayName("logForMultipleGets - mixed roles aggregated, deduped and minors respected")
    void logForMultipleGets_mixedRoles_and_dedup() {
        // e1: adult defendant id 1
        DraftAccountEntity e1 = makeEntity(1L, "u1", """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "offences": []
            }
            """);

        // e2: pgToPay id 2 (acts as Parent/Guardian and Defendant)
        DraftAccountEntity e2 = makeEntity(2L, "u2", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "offences": []
            }
            """);

        // e3: duplicate of e2 to test dedupe
        DraftAccountEntity e3 = makeEntity(2L, "u2", """
            {
              "account_type":"Fine",
              "defendant_type":"pgToPay",
              "offences": []
            }
            """);

        // e4: adult with minor -> will add Minor Creditor for id 3
        DraftAccountEntity e4 = makeEntity(3L, "u3", """
            {
              "account_type":"Fine",
              "defendant_type":"adultOrYouthOnly",
              "offences":[
                {
                  "impositions":[
                    {
                      "minor_creditor":{
                        "company_flag": false
                      }
                    }
                  ]
                }
              ]
            }
            """);

        List<DraftAccountEntity> inputs = Arrays.asList(e1, e2, e3, e4);

        String expectedIp = "203.0.113.200";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-08-08T08:08:08Z");

        // Expect 3 calls: DEFENDANT, PARENT_OR_GUARDIAN, MINOR_CREDITOR
        List<PersonalDataProcessingLogDetails> calls =
            runAndCapturePdplForMultipleGets(inputs, Action.GET, expectedIp, expectedNow, 3);

        // map calls by businessIdentifier for easy assertions
        var byBusiness = calls.stream().collect(
            Collectors.toMap(PersonalDataProcessingLogDetails::getBusinessIdentifier,
                c -> c));

        // DEFENDANT should contain unique ids 1,2,3 -> three participants
        PersonalDataProcessingLogDetails defendantCall = byBusiness.get("Get Draft Account - Defendant");
        assertThat(defendantCall).isNotNull();
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, defendantCall.getCategory());
        assertEquals(expectedIp, defendantCall.getIpAddress());
        assertEquals(expectedNow, defendantCall.getCreatedAt());
        assertThat(defendantCall.getIndividuals()).hasSize(3);
        // ensure identifiers present
        List<String> defendantIds = defendantCall.getIndividuals().stream()
            .map(ParticipantIdentifier::getIdentifier)
            .collect(Collectors.toList());
        assertThat(defendantIds).containsExactlyInAnyOrder("1", "2", "3");

        // PARENT_OR_GUARDIAN should contain only id 2 (deduped)
        PersonalDataProcessingLogDetails pgCall = byBusiness.get("Get Draft Account - Parent or Guardian");
        assertThat(pgCall).isNotNull();
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, pgCall.getCategory());
        assertThat(pgCall.getIndividuals()).hasSize(1);
        assertEquals("2", pgCall.getIndividuals().getFirst().getIdentifier());

        // MINOR_CREDITOR should contain only id 3
        PersonalDataProcessingLogDetails minorCall = byBusiness.get("Get Draft Account - Minor Creditor");
        assertThat(minorCall).isNotNull();
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, minorCall.getCategory());
        assertThat(minorCall.getIndividuals()).hasSize(1);
        assertEquals("3", minorCall.getIndividuals().getFirst().getIdentifier());
    }

    @Test
    @DisplayName("logForMultipleGets rejects unknown defendant_type")
    void logForMultipleGets_rejectsUnknownType() {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1A_1_3, RELEASE_1A_1_3_ENABLED_PROPERTY, false)).thenReturn(true);
        DraftAccountEntity company = makeEntity(10L, "u10", """
        {
          "account_type":"Fine",
          "defendant_type":"company",
          "offences": []
        }
            """);

        DraftAccountEntity unknown = makeEntity(11L, "u11", """
        {
          "account_type":"Fine",
          "defendant_type":"weirdType",
          "offences": []
        }
            """);

        DraftAccountEntity known = makeEntity(12L, "u12", "{\"defendant_type\":\"adultOrYouthOnly\"}");
        List<DraftAccountEntity> inputs = Arrays.asList(company, known, unknown);

        String expectedIp = "203.0.113.201";
        OffsetDateTime expectedNow = OffsetDateTime.parse("2025-09-09T09:09:09Z");

        UserState userState = Mockito.mock(UserState.class);

        DraftAccountPdplLoggingService svc = serviceWithNow(expectedNow);

        try (MockedStatic<LogUtil> logUtilMock = Mockito.mockStatic(LogUtil.class)) {
            logUtilMock.when(LogUtil::getIpAddress).thenReturn(expectedIp);
            assertThrows(PdplLoggingException.class, () -> svc.logForMultipleGets(inputs, Action.GET, userState));
        }

        verify(loggingService, times(0)).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("logForMultipleGets logs unknown defendant_type and continues when release flag is disabled")
    void logForMultipleGets_logsUnknownTypeWhenReleaseFlagIsDisabled() {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1A_1_3, RELEASE_1A_1_3_ENABLED_PROPERTY, false)).thenReturn(false);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
        DraftAccountEntity unknown = makeEntity(11L, "u11", "{\"defendant_type\":\"weirdType\"}");
        DraftAccountEntity known = makeEntity(12L, "u12", "{\"defendant_type\":\"adultOrYouthOnly\"}");
        UserState userState = Mockito.mock(UserState.class);
        when(userState.getUserId()).thenReturn(TEST_USER_ID);

        Logger logger = (Logger) LoggerFactory.getLogger("opal.pdplLoggingService");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try (MockedStatic<LogUtil> logUtilMock = Mockito.mockStatic(LogUtil.class)) {
            logUtilMock.when(LogUtil::getIpAddress).thenReturn("203.0.113.201");
            serviceWithNow(OffsetDateTime.parse("2025-09-09T09:09:09Z"))
                .logForMultipleGets(List.of(unknown, known), Action.GET, userState);
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
            .containsExactly("Unknown defendant_type 'weirdType', skipping defendant/pg logs");
        verify(loggingService).personalDataAccessLogAsync(any());
        verify(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            eq(RELEASE_1A_1_3), eq(RELEASE_1A_1_3_ENABLED_PROPERTY), eq(false));
    }
}
