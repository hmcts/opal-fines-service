package uk.gov.hmcts.opal.service.opal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.controllers.util.UserStateUtil.allPermissionsUser;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY;

import com.fasterxml.jackson.core.JsonProcessingException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.EnforcementStatus;
import uk.gov.hmcts.opal.dto.common.EnforcementOverride;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.result.ResultOpalEntity;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.generated.model.RemoveEnforcementHoldRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.RemoveEnforcementHoldResponseDefendantAccount;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountPartiesEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountStatus;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.exception.UnprocessableException;
import uk.gov.hmcts.opal.generated.model.AddEnforcementRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.AddEnforcementResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.AddPaymentTermsRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.EnforcementInstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementResultIdCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementResultResponseDefendantAccount;
import uk.gov.hmcts.opal.mapper.EnforcementPaymentTermsMapper;
import uk.gov.hmcts.opal.repository.CourtRepository;
import uk.gov.hmcts.opal.service.AccountNoteContext;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.persistence.DebtorDetailRepositoryService;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountRepositoryService;
import uk.gov.hmcts.opal.service.persistence.EnforcementRepositoryService;
import uk.gov.hmcts.opal.service.persistence.OpalEnforcerRepositoryService;
import uk.gov.hmcts.opal.service.persistence.OpalLocalJusticeAreaRepositoryService;
import uk.gov.hmcts.opal.service.persistence.ResultOpalRepositoryService;
import uk.gov.hmcts.opal.service.proxy.NotesProxy;
import uk.gov.hmcts.opal.util.VersionUtils;

@ExtendWith(MockitoExtension.class)
class OpalDefendantAccountEnforcementServiceTest {

    private static final Long DEFENDANT_ACCOUNT_ID = 1001L;
    private static final Short BUSINESS_UNIT_ID = 2002;
    private static final String BUSINESS_UNIT_USER_ID = "bu-user-123";
    private static final String IF_MATCH = "7";
    private static final String USER_NAME = "test.user";
    private static final String PROSECUTOR_CASE_REFERENCE = "PCR-12345";
    private static final Long ENFORCEMENT_ID = 9876L;
    private static final String RESULT_ID_AS_STRING = "ABDC";

    @Mock
    private AmendmentService amendmentService;

    @Mock
    private ReportEntryService reportEntryService;

    @Mock
    private EnforcementRepositoryService enforcementRepositoryService;

    @Mock
    private DebtorDetailRepositoryService debtorDetailRepositoryService;

    @Mock
    private ResultOpalRepositoryService resultRepositoryService;

    @Mock
    private OpalEnforcerRepositoryService enforcerRepositoryService;

    @Mock
    private OpalLocalJusticeAreaRepositoryService opalLocalJusticeAreaRepositoryService;

    @Mock
    private NotesProxy notesProxy;

    @Mock
    private UserStateService userStateService;

    @Mock
    private DefendantAccountRepositoryService defendantAccountRepositoryService;

    @Mock
    private CourtRepository courtRepository;


    @Mock
    private OpalDefendantAccountPaymentTermsService defendantAccountPaymentTermsService;

    @Mock
    private DefendantAccountControlValidator defendantAccountControlValidator;

    @Mock
    private FeatureToggleApi featureToggleApi;

    @Spy
    private EnforcementPaymentTermsMapper enforcementPaymentTermsMapper =
        Mappers.getMapper(EnforcementPaymentTermsMapper.class);

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Spy
    private Clock clock = Clock.fixed(
        Instant.parse("2026-04-22T00:00:00Z"),
        ZoneOffset.UTC
    );

    @InjectMocks
    private OpalDefendantAccountEnforcementService service;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"unknown", "32768", "32767"})
    void addEnforcementRejectsInvalidOrUnknownEnforcerCodesBeforePersistence(String response) {
        var request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(List.of(new EnforcementResultResponseDefendantAccount()
                .parameterName("enforcer_code").response(response))).build();
        assertThrows(InvalidReferenceValidationException.class, () -> service.addEnforcement(
            DEFENDANT_ACCOUNT_ID, BUSINESS_UNIT_ID, BUSINESS_UNIT_USER_ID, IF_MATCH, request));
        verifyNoInteractions(enforcementRepositoryService, defendantAccountRepositoryService);
    }

    @Test
    void buildEnforcementOverride_whenOverrideIdsPresent_buildsMappedOverride() {
        DefendantAccountEntity entity = DefendantAccountEntity.builder()
            .enforcementOverrideResultId("FWEC")
            .enforcementOverrideEnforcerCode((short) 21)
            .businessUnit(BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build())
            .enforcementOverrideTfoLjaId((short) 66)
            .build();

        ResultOpalEntity result = ResultOpalEntity.builder()
            .resultId("FWEC")
            .resultTitle("Witness Expenses")
            .build();

        OpalEnforcerEntity enforcer = OpalEnforcerEntity.builder()
            .enforcerCode((short) 21)
            .name("North East Enforcement")
            .build();

        OpalLocalJusticeAreaEntity lja = OpalLocalJusticeAreaEntity.builder()
            .localJusticeAreaId((short) 66)
            .name("Tyne & Wear LJA")
            .build();

        when(resultRepositoryService.getResultById("FWEC")).thenReturn(java.util.Optional.of(result));
        when(enforcerRepositoryService.findByCode((short) 21))
            .thenReturn(java.util.Optional.of(enforcer));
        when(opalLocalJusticeAreaRepositoryService.getLjaById((short) 66))
            .thenReturn(java.util.Optional.of(lja));

        EnforcementOverride override = service.buildEnforcementOverride(entity);

        assertNotNull(override);
        assertNotNull(override.getEnforcementOverrideResult());
        assertEquals("FWEC", override.getEnforcementOverrideResult().getEnforcementOverrideId());
        assertNotNull(override.getEnforcer());
        assertEquals((short) 21, override.getEnforcer().getEnforcerCode());
        assertNotNull(override.getLja());
        assertEquals((short) 66, override.getLja().getLjaId());
    }

    @Test
    void buildEnforcementOverride_withOnlyEnforcerCodeDoesNotRequireAnLjaOrBusinessUnit() {
        var entity = DefendantAccountEntity.builder().enforcementOverrideEnforcerCode((short) 21).build();
        when(enforcerRepositoryService.findByCode((short) 21)).thenReturn(Optional.of(
            OpalEnforcerEntity.builder().enforcerCode((short) 21).name("National enforcer").build()));

        var override = service.buildEnforcementOverride(entity);

        assertEquals((short) 21, override.getEnforcer().getEnforcerCode());
        assertEquals("National enforcer", override.getEnforcer().getEnforcerName());
        assertNull(override.getLja());
        verifyNoInteractions(opalLocalJusticeAreaRepositoryService);
    }

    @Test
    void buildEnforcementOverride_whenAllOverrideIdsNull_returnsNull() {
        DefendantAccountEntity entity = DefendantAccountEntity.builder().build();

        EnforcementOverride override = service.buildEnforcementOverride(entity);

        assertNull(override);
        verifyNoInteractions(resultRepositoryService, enforcerRepositoryService,
            opalLocalJusticeAreaRepositoryService);
    }

    @Test
    void addEnforcement_whenResultResponsesAreNull_persistsEmptyResultResponses() throws JsonProcessingException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(null)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            null,
            "{}",
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void toResultResponsesMap_whenResponsesNull_returnsEmptyMap() throws Exception {
        Map<String, String> result = invokeToResultResponsesMap(null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void toResultResponsesMap_skipsNullEntriesAndEntriesWithoutParameterName() throws Exception {
        List<EnforcementResultResponseDefendantAccount> responses = new ArrayList<>();
        responses.add(null);
        responses.add(new EnforcementResultResponseDefendantAccount().parameterName(null).response("ignored"));
        responses.add(new EnforcementResultResponseDefendantAccount().parameterName("reason").response("a"));

        Map<String, String> result = invokeToResultResponsesMap(responses);

        assertEquals(1, result.size());
        assertEquals("a", result.get("reason"));
    }

    @Test
    void testAddEnforcement_whenGivenAllFields_createsEnforcement() throws JacksonException {
        mockAuthorisedUser();
        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);
        when(courtRepository.findByCourtCodeAndBusinessUnitId((short) 123, BUSINESS_UNIT_ID))
            .thenReturn(Optional.of(CourtLegacyEntity.builder().courtId(654L).build()));
        mockCreatedEnforcement();
        whenFeatureIsEnabled(false);

        when(enforcerRepositoryService.findByCode((short) 21)).thenReturn(Optional.of(
            OpalEnforcerEntity.builder().enforcerCode((short) 21).build()));

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason"),
            new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("14"),
            new EnforcementResultResponseDefendantAccount().parameterName("enforcer_code").response("21"),
            new EnforcementResultResponseDefendantAccount().parameterName("earliest_release_date")
                .response("2026-05-01T00:00:00"),
            new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response("123"),
            new EnforcementResultResponseDefendantAccount().parameterName("hearingdate")
                .response("2026-06-01")
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "reason", "test reason",
            "jail_days", "14",
            "enforcer_code", "21",
            "earliest_release_date", "2026-05-01T00:00:00",
            "courtcode", "123",
            "hearingdate", "2026-06-01"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            14,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            "test reason",
            (short) 21,
            responsesJson,
            LocalDateTime.of(2026, 5, 1, 0, 0, 0),
            654L,
            LocalDateTime.of(2026, 6, 1, 0, 0, 0),
            654L,
            LocalDateTime.of(2026, 6, 1, 0, 0, 0),
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void testAddEnforcement_whenOnlyGivenReason_createsEnforcement() throws JacksonException {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);

        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);
        whenFeatureIsEnabled(false);

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason")
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "reason", "test reason"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            "test reason",
            null,
            responsesJson,
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void testAddEnforcement_whenOnlyGivenJailDays_createsEnforcement() throws JacksonException {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);

        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);
        whenFeatureIsEnabled(false);

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("14")
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "jail_days", "14"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            14,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            null,
            responsesJson,
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void testAddEnforcement_whenLegacyEnforcerIdIsProvided_rejectsRequest() {
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(List.of(
                new EnforcementResultResponseDefendantAccount().parameterName("enforcer_id").response("999")))
            .build();

        assertThrows(InvalidReferenceValidationException.class, () -> service.addEnforcement(
            DEFENDANT_ACCOUNT_ID, BUSINESS_UNIT_ID, BUSINESS_UNIT_USER_ID, IF_MATCH, request));

        verifyNoInteractions(enforcementRepositoryService);
    }

    @Test
    void testAddEnforcement_whenOnlyGivenEnforcer_createsEnforcement() throws JacksonException {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);

        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);

        when(enforcerRepositoryService.findByCode((short) 21)).thenReturn(Optional.of(
            OpalEnforcerEntity.builder().enforcerCode((short) 21).build()));

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("enforcer_code").response("21")
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "enforcer_code", "21"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            (short) 21,
            responsesJson,
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void testAddEnforcement_whenScMapsNewResultResponseNames() throws JacksonException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();
        whenFeatureIsEnabled(true);
        when(enforcerRepositoryService.findByCode((short) 21))
            .thenReturn(Optional.of(OpalEnforcerEntity.builder().enforcerCode((short) 21).build()));

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            EnforcementResultResponseDefendantAccount.builder().parameterName("reason").response("test reason").build(),
            EnforcementResultResponseDefendantAccount.builder().parameterName("jail_days").response("7").build(),
            EnforcementResultResponseDefendantAccount.builder().parameterName("daysindefault").response("14").build(),
            EnforcementResultResponseDefendantAccount.builder().parameterName("enforcer").response("21").build()
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.SC)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "reason", "test reason",
            "jail_days", "7",
            "daysindefault", "14",
            "enforcer", "21"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            "SC",
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            14,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            "test reason",
            (short) 21,
            responsesJson,
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        verify(enforcerRepositoryService).findByCode((short) 21);
        assertCommonResponse(response);
    }

    @Test
    void testAddEnforcement_whenPrisMapsEarliestReleaseDate_createsEnforcement() throws JacksonException {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);

        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);
        whenFeatureIsEnabled(true);

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("earliestreleasedate")
                .response("2026-05-01T00:00:00")
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.PRIS)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        String responsesJson = objectMapper.writeValueAsString(resultResponsesMap(
            "earliestreleasedate", "2026-05-01T00:00:00"
        ));

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            "PRIS",
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            null,
            responsesJson,
            LocalDateTime.of(2026, 5, 1, 0, 0, 0),
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void addEnforcement_whenRelease1b11Enabled_prefersNewResponseNamesAndMapsHearingDetails()
        throws JacksonException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();
        whenFeatureIsEnabled(true);
        when(enforcerRepositoryService.findByCode((short) 21))
            .thenReturn(Optional.of(OpalEnforcerEntity.builder().enforcerCode((short) 21).build()));
        when(courtRepository.findByCourtCodeAndBusinessUnitId((short) 123, BUSINESS_UNIT_ID))
            .thenReturn(Optional.of(CourtLegacyEntity.builder().courtId(654L).build()));

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("enforcer").response("21"),
            new EnforcementResultResponseDefendantAccount().parameterName("earliest_release_date")
                .response("2026-05-01T00:00:00"),
            new EnforcementResultResponseDefendantAccount().parameterName("earliestreleasedate")
                .response("2026-05-02T00:00:00"),
            new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response("123"),
            new EnforcementResultResponseDefendantAccount().parameterName("hearingdate").response("2026-06-01")
        );

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            AddEnforcementRequestDefendantAccount.builder()
                .resultId(EnforcementResultIdCommonStrict.ABDC)
                .enforcementResultResponses(responses)
                .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
                .build()
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            (short) 21,
            objectMapper.writeValueAsString(resultResponsesMap(
                "enforcer", "21",
                "earliest_release_date", "2026-05-01T00:00:00",
                "earliestreleasedate", "2026-05-02T00:00:00",
                "courtcode", "123",
                "hearingdate", "2026-06-01"
            )),
            LocalDateTime.of(2026, 5, 2, 0, 0),
            654L,
            LocalDateTime.of(2026, 6, 1, 0, 0),
            654L,
            LocalDateTime.of(2026, 6, 1, 0, 0),
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );

        assertCommonResponse(response);
    }

    @Test
    void addEnforcement_whenRelease1b11Enabled_andCourtLookupFails_persistsResponsesWithoutMappedValues()
        throws JacksonException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();
        whenFeatureIsEnabled(true);
        when(courtRepository.findByCourtCodeAndBusinessUnitId((short) 123, BUSINESS_UNIT_ID))
            .thenReturn(Optional.empty());

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response("123"),
            new EnforcementResultResponseDefendantAccount().parameterName("unrecognised").response("value")
        );

        service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            AddEnforcementRequestDefendantAccount.builder()
                .resultId(EnforcementResultIdCommonStrict.ABDC)
                .enforcementResultResponses(responses)
                .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
                .build()
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            null,
            objectMapper.writeValueAsString(resultResponsesMap(
                "courtcode", "123",
                "unrecognised", "value"
            )),
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );
    }

    @Test
    void addEnforcement_whenRelease1b11Enabled_mapsLegacyResponseNamesWhenNewNamesAreAbsent()
        throws JacksonException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();
        whenFeatureIsEnabled(true);

        when(enforcerRepositoryService.findByCode((short) 21)).thenReturn(Optional.of(
            OpalEnforcerEntity.builder().enforcerCode((short) 21).build()));

        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason"),
            new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("14"),
            new EnforcementResultResponseDefendantAccount().parameterName("enforcer_code").response("21"),
            new EnforcementResultResponseDefendantAccount().parameterName("earliest_release_date")
                .response("2026-05-01T00:00:00")
        );

        service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            AddEnforcementRequestDefendantAccount.builder()
                .resultId(EnforcementResultIdCommonStrict.ABDC)
                .enforcementResultResponses(responses)
                .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
                .build()
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            14,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            "test reason",
            (short) 21,
            objectMapper.writeValueAsString(resultResponsesMap(
                "reason", "test reason",
                "jail_days", "14",
                "enforcer_code", "21",
                "earliest_release_date", "2026-05-01T00:00:00"
            )),
            LocalDateTime.of(2026, 5, 1, 0, 0),
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );
    }

    @Test
    void addEnforcement_whenRelease1b11Disabled_andCourtDoesNotResolve_persistsResponsesWithoutCourt()
        throws JacksonException {
        mockAuthorisedUser();
        mockDefendantAccount();
        mockCreatedEnforcement();
        whenFeatureIsEnabled(false);
        when(courtRepository.findByCourtCodeAndBusinessUnitId((short) 123, BUSINESS_UNIT_ID))
            .thenReturn(Optional.empty());

        service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            AddEnforcementRequestDefendantAccount.builder()
                .resultId(EnforcementResultIdCommonStrict.ABDC)
                .enforcementResultResponses(List.of(
                    new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response("123")
                ))
                .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
                .build()
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            RESULT_ID_AS_STRING,
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            PROSECUTOR_CASE_REFERENCE,
            "ACCOUNT_ENQUIRY",
            null,
            BUSINESS_UNIT_USER_ID,
            USER_NAME,
            null,
            null,
            objectMapper.writeValueAsString(resultResponsesMap("courtcode", "123")),
            null,
            null,
            null,
            null,
            null,
            VersionUtils.extractBigInteger(IF_MATCH).longValue()
        );
    }

    @Test
    void testAddEnforcement_whenGivenPaymentTerms_callsPaymentTermsService() throws JacksonException {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);

        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);

        when(defendant.getVersion()).thenReturn(VersionUtils.extractBigInteger(IF_MATCH));

        EnforcementPaymentTermsCommonStrict paymentTerms = new EnforcementPaymentTermsCommonStrict()
            .daysInDefault(7)
            .dateDaysInDefaultImposed(LocalDate.of(2026, 4, 12))
            .extension(true)
            .reasonForExtension("test reason")
            .paymentTermsType(new EnforcementPaymentTermsTypeCommonStrict()
                .paymentTermsTypeCode(EnforcementPaymentTermsTypeCommonStrict.PaymentTermsTypeCodeEnum.B))
            .effectiveDate(LocalDate.of(2026, 5, 28))
            .instalmentPeriod(new EnforcementInstalmentPeriodCommonStrict()
                .instalmentPeriodCode(EnforcementInstalmentPeriodCommonStrict.InstalmentPeriodCodeEnum.W))
            .lumpSumAmount(BigDecimal.valueOf(100000))
            .instalmentAmount(BigDecimal.valueOf(0.50))
            .postedDetails(null);

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(Collections.emptyList())
            .paymentTerms(paymentTerms)
            .build();

        AddEnforcementResponseDefendantAccount response = service.addEnforcement(
            DEFENDANT_ACCOUNT_ID,
            BUSINESS_UNIT_ID,
            BUSINESS_UNIT_USER_ID,
            IF_MATCH,
            request
        );

        verify(enforcementRepositoryService).addDefendantAccountEnforcement(
            eq(RESULT_ID_AS_STRING),
            eq(DEFENDANT_ACCOUNT_ID),
            eq(BUSINESS_UNIT_ID),
            eq(PROSECUTOR_CASE_REFERENCE),
            eq("ACCOUNT_ENQUIRY"),
            eq(null),
            eq(BUSINESS_UNIT_USER_ID),
            eq(USER_NAME),
            eq(null),
            eq(null),
            eq("{}"),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            eq(VersionUtils.extractBigInteger(IF_MATCH).longValue())
        );

        assertCommonResponse(response);

        verify(defendantAccountPaymentTermsService).addPaymentTermsPreservingLastEnforcement(
            eq(DEFENDANT_ACCOUNT_ID),
            eq(BUSINESS_UNIT_ID.toString()),
            eq(BUSINESS_UNIT_USER_ID),
            eq(USER_NAME),
            eq(IF_MATCH),
            ArgumentMatchers.any(AddPaymentTermsRequestDefendantAccount.class)
        );
    }

    @Test
    void removeEnforcementHold_whenValidRequest_clearsHoldAddsNoteAndReturnsResponse() {
        // arrange
        Long defendantAccountId = 77L;
        Short businessUnitId = 10;
        String businessUnitUserId = "BU-USER-1";
        String ifMatch = "\"7\"";
        String updatedIfMatch = "\"7\"";

        RemoveEnforcementHoldRequestDefendantAccount request =
            RemoveEnforcementHoldRequestDefendantAccount.builder()
                .reason("remove hold reason")
                .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .lastEnforcement("NOENF")
            .versionNumber(7L)
            .build();

        UserState userState = allPermissionsUser();
        LocalDate expectedLastMovementDate = LocalDate.of(2026, 4, 22);
        ArgumentCaptor<AddNoteRequestNotes> addNoteRequestCaptor =
            ArgumentCaptor.forClass(AddNoteRequestNotes.class);
        ArgumentCaptor<AccountNoteContext> accountNoteContextCaptor = ArgumentCaptor.forClass(AccountNoteContext.class);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);
        when(defendantAccountRepositoryService.saveAndFlush(defendantEntity)).thenReturn(defendantEntity);

        try (MockedStatic<VersionUtils> versionUtils = mockStatic(VersionUtils.class)) {
            versionUtils.when(() -> VersionUtils.verifyIfMatch(
                defendantEntity,
                ifMatch,
                defendantAccountId,
                "removeEnforcementHold"
            )).thenAnswer(invocation -> null);
            versionUtils.when(() -> VersionUtils.createETag(defendantEntity)).thenReturn(updatedIfMatch);

            // act
            RemoveEnforcementHoldResponseDefendantAccount result =
                service.removeEnforcementHold(
                    defendantAccountId,
                    businessUnitId,
                    businessUnitUserId,
                    ifMatch,
                    request
                );

            // assert
            assertNotNull(result);
            assertEquals(String.valueOf(defendantAccountId), result.getDefendantAccountId());
            assertEquals(BigInteger.valueOf(7L), result.getVersion());
            assertNull(defendantEntity.getLastEnforcement());
            assertEquals(expectedLastMovementDate, defendantEntity.getLastMovementDate());

            verify(userStateService).getUserStateV1FromSecurityContext();
            verify(defendantAccountRepositoryService).findById(defendantAccountId);
            verify(amendmentService).auditInitialiseStoredProc(
                defendantAccountId,
                AssociatedRecordType.DEFENDANT_ACCOUNTS
            );
            verify(defendantAccountRepositoryService).saveAndFlush(defendantEntity);
            verify(notesProxy).addNote(
                addNoteRequestCaptor.capture(),
                eq(updatedIfMatch),
                eq(userState),
                accountNoteContextCaptor.capture()
            );
            verifyNoInteractions(reportEntryService);
            verify(amendmentService).auditFinaliseStoredProc(
                defendantAccountId,
                AssociatedRecordType.DEFENDANT_ACCOUNTS,
                businessUnitId,
                businessUnitUserId,
                userState.getUserName(),
                null,
                "Remove Enforcement Hold"
            );

            assertNotNull(addNoteRequestCaptor.getValue());
            NoteCommon capturedNote = addNoteRequestCaptor.getValue().getActivityNote();
            assertNotNull(capturedNote);
            assertEquals(NoteCommon.RecordTypeEnum.DEFENDANT_ACCOUNTS, capturedNote.getRecordType());
            assertEquals(String.valueOf(defendantAccountId), capturedNote.getRecordId());
            assertEquals("remove hold reason", capturedNote.getNoteText());
            assertEquals(NoteCommon.NoteTypeEnum.AA, capturedNote.getNoteType());

            AccountNoteContext capturedTarget = accountNoteContextCaptor.getValue();
            assertEquals(DefendantAccountEntity.class, capturedTarget.accountClass());
            assertEquals(defendantAccountId, capturedTarget.accountId());
            assertEquals(businessUnitId, capturedTarget.businessUnitId());
            assertEquals(AssociatedRecordType.DEFENDANT_ACCOUNTS, capturedTarget.associatedRecordType());
            versionUtils.verify(() -> VersionUtils.createETag(defendantEntity));
        }
    }

    @Test
    void removeEnforcementHold_whenIfMatchBlank_throwsResourceConflictException() {
        Long defendantAccountId = 77L;
        Short businessUnitId = 10;
        String businessUnitUserId = "BU-USER-1";

        RemoveEnforcementHoldRequestDefendantAccount request =
            RemoveEnforcementHoldRequestDefendantAccount.builder()
                .reason("remove hold reason")
                .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .lastEnforcement("NOENF")
            .versionNumber(7L)
            .build();

        UserState userState = allPermissionsUser();

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);

        ResourceConflictException ex = assertThrows(
            ResourceConflictException.class,
            () -> service.removeEnforcementHold(
                defendantAccountId,
                businessUnitId,
                businessUnitUserId,
                "   ",
                request
            )
        );

        assertNotNull(ex);
        assertEquals("Defendant Account", ex.getResourceType());
        assertEquals(String.valueOf(defendantAccountId), ex.getResourceId());
        assertEquals("If-Match header is required", ex.getConflictReason());
        assertSame(defendantEntity, ex.getVersioned());

        verify(userStateService).getUserStateV1FromSecurityContext();
        verify(defendantAccountRepositoryService).findById(defendantAccountId);
        verifyNoInteractions(amendmentService, reportEntryService, notesProxy);
        verifyNoMoreInteractions(defendantAccountRepositoryService);
    }

    @Test
    void removeEnforcementHold_whenAccountControlsFail_throwsBeforeMutation() {
        Long defendantAccountId = 77L;
        Short businessUnitId = 10;
        String businessUnitUserId = "BU-USER-1";
        String ifMatch = "\"7\"";

        RemoveEnforcementHoldRequestDefendantAccount request =
            RemoveEnforcementHoldRequestDefendantAccount.builder()
                .reason("remove hold reason")
                .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .lastEnforcement("NOENF")
            .versionNumber(7L)
            .build();
        UnprocessableException exception = new UnprocessableException("blocked");

        UserState userState = allPermissionsUser();

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);
        doThrow(exception).when(defendantAccountControlValidator).validateCanRemoveEnforcementHold(defendantEntity);

        try (MockedStatic<VersionUtils> versionUtils = mockStatic(VersionUtils.class)) {
            versionUtils.when(() -> VersionUtils.verifyIfMatch(
                defendantEntity,
                ifMatch,
                defendantAccountId,
                "removeEnforcementHold"
            )).thenAnswer(invocation -> null);

            UnprocessableException result = assertThrows(
                UnprocessableException.class,
                () -> service.removeEnforcementHold(
                    defendantAccountId,
                    businessUnitId,
                    businessUnitUserId,
                    ifMatch,
                    request
                )
            );

            assertEquals(exception, result);
            verify(defendantAccountControlValidator).validateCanRemoveEnforcementHold(defendantEntity);
            verifyNoInteractions(amendmentService, reportEntryService, notesProxy);
            verify(defendantAccountRepositoryService, never()).saveAndFlush(defendantEntity);
            assertEquals("NOENF", defendantEntity.getLastEnforcement());
        }
    }

    @Test
    void removeEnforcementHold_whenNoEnforcementHold_throwsResourceConflictException() {
        Long defendantAccountId = 77L;
        Short businessUnitId = 10;
        String businessUnitUserId = "BU-USER-1";
        String ifMatch = "\"7\"";

        RemoveEnforcementHoldRequestDefendantAccount request =
            RemoveEnforcementHoldRequestDefendantAccount.builder()
                .reason("remove hold reason")
                .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .lastEnforcement(null)
            .versionNumber(7L)
            .build();

        UserState userState = allPermissionsUser();

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);

        try (MockedStatic<VersionUtils> versionUtils = mockStatic(VersionUtils.class)) {
            versionUtils.when(() -> VersionUtils.verifyIfMatch(
                defendantEntity,
                ifMatch,
                defendantAccountId,
                "removeEnforcementHold"
            )).thenAnswer(invocation -> null);

            ResourceConflictException ex = assertThrows(
                ResourceConflictException.class,
                () -> service.removeEnforcementHold(
                    defendantAccountId,
                    businessUnitId,
                    businessUnitUserId,
                    ifMatch,
                    request
                )
            );

            assertNotNull(ex);
            assertEquals("Defendant Account", ex.getResourceType());
            assertEquals(String.valueOf(defendantAccountId), ex.getResourceId());
            assertEquals("No enforcement hold to remove", ex.getConflictReason());
            assertSame(defendantEntity, ex.getVersioned());

            verify(userStateService).getUserStateV1FromSecurityContext();
            verify(defendantAccountRepositoryService).findById(defendantAccountId);
            verifyNoInteractions(amendmentService, reportEntryService, notesProxy);
            verifyNoMoreInteractions(defendantAccountRepositoryService);
        }
    }

    @Test
    void removeEnforcementHold_whenSaveThrowsOptimisticLockingException_bubblesUpException() {
        Long defendantAccountId = 77L;
        Short businessUnitId = 10;
        String businessUnitUserId = "BU-USER-1";
        String ifMatch = "\"7\"";

        RemoveEnforcementHoldRequestDefendantAccount request =
            RemoveEnforcementHoldRequestDefendantAccount.builder()
                .reason("remove hold reason")
                .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .lastEnforcement("NOENF")
            .versionNumber(7L)
            .build();

        UserState userState = allPermissionsUser();

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);
        doThrow(new ObjectOptimisticLockingFailureException(defendantEntity.getClass(), defendantAccountId))
            .when(defendantAccountRepositoryService)
            .saveAndFlush(defendantEntity);

        try (MockedStatic<VersionUtils> versionUtils = mockStatic(VersionUtils.class)) {
            versionUtils.when(() -> VersionUtils.verifyIfMatch(
                defendantEntity,
                ifMatch,
                defendantAccountId,
                "removeEnforcementHold"
            )).thenAnswer(invocation -> null);

            ObjectOptimisticLockingFailureException ex = assertThrows(
                ObjectOptimisticLockingFailureException.class,
                () -> service.removeEnforcementHold(
                    defendantAccountId,
                    businessUnitId,
                    businessUnitUserId,
                    ifMatch,
                    request
                )
            );

            assertNotNull(ex);
            assertEquals(defendantEntity.getClass().getName(), ex.getPersistentClassName());
            assertEquals(defendantAccountId, ex.getIdentifier());

            verify(userStateService).getUserStateV1FromSecurityContext();
            verify(defendantAccountRepositoryService).findById(defendantAccountId);
            verify(amendmentService).auditInitialiseStoredProc(
                defendantAccountId,
                AssociatedRecordType.DEFENDANT_ACCOUNTS
            );
            verify(defendantAccountRepositoryService).saveAndFlush(defendantEntity);
            verify(amendmentService, never()).auditFinaliseStoredProc(
                eq(defendantAccountId),
                eq(AssociatedRecordType.DEFENDANT_ACCOUNTS),
                eq(businessUnitId),
                eq(businessUnitUserId),
                eq(userState.getUserName()),
                isNull(),
                eq("Remove Enforcement Hold")
            );
            verifyNoInteractions(reportEntryService, notesProxy);
        }
    }

    @Test
    void getEnforcementStatus_whenNoRecentEnforcement_returnsStatusWithoutLastEnforcementAction() {
        Long defendantAccountId = 77L;

        PartyEntity party = PartyEntity.builder()
            .partyId(88L)
            .organisation(false)
            .birthDate(LocalDate.of(1990, 1, 1))
            .build();

        DefendantAccountPartiesEntity defendantParty = DefendantAccountPartiesEntity.builder()
            .party(party)
            .associationType(AssociationType.DEFENDANT)
            .build();

        DefendantAccountEntity defendantEntity = DefendantAccountEntity.builder()
            .defendantAccountId(defendantAccountId)
            .accountStatus(DefendantAccountStatus.LIVE)
            .jailDays(12)
            .parties(List.of(defendantParty))
            .build();

        when(defendantAccountRepositoryService.findById(defendantAccountId)).thenReturn(defendantEntity);
        when(enforcementRepositoryService.getEnforcementMostRecent(defendantAccountId, null))
            .thenReturn(java.util.Optional.empty());
        when(debtorDetailRepositoryService.findByPartyId(88L)).thenReturn(java.util.Optional.of(
            DebtorDetailEntity.builder().partyId(88L).build()
        ));

        EnforcementStatus status = service.getEnforcementStatus(defendantAccountId);

        assertNotNull(status);
        assertNull(status.getLastEnforcementAction());
        assertNull(status.getEnforcementOverride());
        assertNull(status.getNextEnforcementActionData());
    }

    private void assertCommonResponse(AddEnforcementResponseDefendantAccount response) {
        assertEquals(String.valueOf(DEFENDANT_ACCOUNT_ID), response.getDefendantAccountId());
        assertEquals(BigInteger.ZERO, response.getVersion());
        assertEquals(String.valueOf(ENFORCEMENT_ID), response.getEnforcementId());
        verify(defendantAccountRepositoryService).refresh(ArgumentMatchers.any(DefendantAccountEntity.class));
    }

    private void mockAuthorisedUser() {
        UserState userState = mock(UserState.class);
        when(userState.getUserName()).thenReturn(USER_NAME);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
    }

    private void mockDefendantAccount() {
        DefendantAccountEntity defendant = mock(DefendantAccountEntity.class);
        when(defendant.getProsecutorCaseReference()).thenReturn(PROSECUTOR_CASE_REFERENCE);
        when(defendantAccountRepositoryService.findById(DEFENDANT_ACCOUNT_ID)).thenReturn(defendant);
    }

    private void mockCreatedEnforcement() {
        when(enforcementRepositoryService.addDefendantAccountEnforcement(
            anyString(),
            anyLong(),
            anyShort(),
            anyString(),
            anyString(),
            nullable(Integer.class),
            anyString(),
            anyString(),
            nullable(String.class),
            nullable(Short.class),
            anyString(),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            nullable(Long.class),
            nullable(LocalDateTime.class),
            anyLong()
        )).thenReturn(ENFORCEMENT_ID);
    }

    private void whenFeatureIsEnabled(boolean enabled) {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1B_1_1,
            RELEASE_1B_1_1_ENABLED_PROPERTY,
            false
        )).thenReturn(enabled);
    }

    private Map<String, String> resultResponsesMap(String... keyValues) {
        Map<String, String> resultResponses = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            resultResponses.put(keyValues[i], keyValues[i + 1]);
        }
        return resultResponses;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> invokeToResultResponsesMap(List<EnforcementResultResponseDefendantAccount> responses)
        throws Exception {
        Method method = OpalDefendantAccountEnforcementService.class
            .getDeclaredMethod("toResultResponsesMap", List.class);
        method.setAccessible(true);
        return (Map<String, String>) method.invoke(service, responses);
    }

}
