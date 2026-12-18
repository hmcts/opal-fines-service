package uk.gov.hmcts.opal.controllers.r1a;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.SchemaPaths;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.logging.SecurityEventLoggingService;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.repository.ResultOpalRepository;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultOpalEntity;
import uk.gov.hmcts.opal.entity.result.ResultType;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.gov.hmcts.opal.util.FeatureFlags;

@ActiveProfiles({"integration"})
@Sql(
    scripts = {
        "classpath:db/deleteData/delete_from_draft_account_reference_validation_data.sql",
        "classpath:db/insertData/insert_into_draft_account_reference_validation_data.sql",
        "classpath:db/deleteData/delete_from_draft_accounts.sql",
        "classpath:db/insertData/insert_into_draft_accounts.sql"
    },
    executionPhase = BEFORE_TEST_CLASS
)
@Sql(
    scripts = {
        "classpath:db/deleteData/delete_from_draft_accounts.sql",
        "classpath:db/deleteData/delete_from_draft_account_reference_validation_data.sql"
    },
    executionPhase = AFTER_TEST_CLASS
)
@DisplayName("CommonDraftAccountControllerIntegrationTest")
class CommonDraftAccountControllerIntegrationTest extends AbstractIntegrationTest {

    static final Short BU_ID = (short)73;
    static final String URL_BASE = "/draft-accounts";
    static final int VALID_FINE_ORIGINATOR_ID = 32001;
    static final String VALID_FINE_ORIGINATOR_NAME = "Draft Account Validation LJA";
    static final long VALID_PROSECUTOR_ORIGINATOR_ID = 9210L;
    static final String VALID_PROSECUTOR_ORIGINATOR_NAME = "Draft Account Validation Prosecutor";
    static final String LEGACY_PROSECUTOR_ORIGINATOR_NAME = "Legacy Draft Account Validation Prosecutor";
    static final long LEGACY_ONLY_PROSECUTOR_ORIGINATOR_ID = 9211L;
    static final String LEGACY_ONLY_PROSECUTOR_ORIGINATOR_NAME = "Legacy Only Draft Account Prosecutor";
    static final long OPAL_ONLY_PROSECUTOR_ORIGINATOR_ID = 9212L;
    static final String OPAL_ONLY_PROSECUTOR_ORIGINATOR_NAME = "Opal Only Draft Account Prosecutor";
    static final String GET_DRAFT_ACCOUNT_RESPONSE = SchemaPaths.DRAFT_ACCOUNT + "/getDraftAccountResponse.json";
    static final String GET_DRAFT_ACCOUNTS_RESPONSE = SchemaPaths.DRAFT_ACCOUNT + "/getDraftAccountsResponse.json";
    static final LocalDate TIMELINE_STATUS_DATE = LocalDate.of(2026, 4, 22);
    static final OffsetDateTime FIXED_DATE_TIME = TIMELINE_STATUS_DATE.atStartOfDay().atOffset(ZoneOffset.UTC);
    private static final Clock FIXED_CLOCK = Clock.fixed(
        FIXED_DATE_TIME.toInstant(),
        ZoneOffset.UTC
    );

    @MockitoBean
    LoggingService loggingService;

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    void setPdplReleaseEnabled(boolean enabled) {
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
    }

    @MockitoBean
    SecurityEventLoggingService securityEventLoggingService;

    @Autowired
    JsonSchemaValidationService jsonSchemaValidationService;

    @TestBean(name = "clock", methodName = "fixedClock", enforceOverride = true)
    Clock clock;

    @Autowired
    protected DraftAccountRepository draftAccountRepository;

    @Autowired
    private ResultOpalRepository resultOpalRepository;

    @Autowired
    private ResultLegacyRepository resultLegacyRepository;

    protected void seedConflictingImpositionResults() {
        for (boolean opalImposition : new boolean[] {true, false}) {
            String id = opalImposition ? "OPIM" : "LGIM";
            resultOpalRepository.saveAndFlush(ResultOpalEntity.builder().resultId(id).resultTitle(id)
                .resultType(ResultType.RESULT).active(true).imposition(opalImposition).build());
            resultLegacyRepository.saveAndFlush(ResultLegacyEntity.builder().resultId(id).resultTitle(id)
                .resultTitleCy(id).resultType(ResultType.RESULT).active(true).imposition(!opalImposition)
                .impositionAccruing(false).build());
        }
    }

    protected void seedConflictingEnforcementResults() {
        for (boolean opalEnforcement : new boolean[] {true, false}) {
            String id = opalEnforcement ? "PRIS" : "NOENF";
            resultOpalRepository.saveAndFlush(ResultOpalEntity.builder().resultId(id).resultTitle(id)
                .resultType(ResultType.RESULT).active(true).enforcement(opalEnforcement).build());
            resultLegacyRepository.saveAndFlush(ResultLegacyEntity.builder().resultId(id).resultTitle(id)
                .resultTitleCy(id).resultType(ResultType.RESULT).active(true).enforcement(!opalEnforcement)
                .impositionAccruing(false).build());
        }
    }

    static Clock fixedClock() {
        return FIXED_CLOCK;
    }

    @BeforeEach
    void setupDefaults() {
        lenient().when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    protected static String validUpdateRequestBody(Long businessUnitId, DraftAccountStatus status, String reasonText) {
        return validUpdateRequestBody(businessUnitId.toString(), status.getLabel(), reasonText);
    }

    protected static String validUpdateRequestBody(String businessUnit, String status, String delta) {
        return """
            {
              "account_status": "%2$s",
              "business_unit_id": %1$s,
              "reason_text": "Reason %3$s"
            }
            """.formatted(businessUnit, status, delta);
    }

    protected static String validBankingInterfacesUpdateRequestBody(DraftAccountStatus status, String reasonText) {
        return """
            {
              "account_status": "%1$s",
              "reason_text": "Reason %2$s"
            }
            """.formatted(status.getLabel(), reasonText);
    }

    protected static String validTimelineDataJson() {
        return """
            [
                {
                    "username": "johndoe456",
                    "status": "Active",
                    "status_date": "2023-11-01",
                    "reason_text": "Account successfully activated after review."
                },
                {
                    "username": "janedoe789",
                    "status": "Pending",
                    "status_date": "2023-12-05",
                    "reason_text": "Awaiting additional documentation for verification."
                },
                {
                    "username": "mikebrown012",
                    "status": "Suspended",
                    "status_date": "2023-10-15",
                    "reason_text": "Violation of terms of service."
                }
            ]""";
    }

    protected String getIfMatchForDraftAccount(long draftAccountId) throws Exception {
        return mockMvc.perform(get(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("Accept", "application/json"))
            .andReturn()
            .getResponse()
            .getHeader("ETag");
    }

    DraftAccountEntity copyDraftAccount(DraftAccountEntity seed, DraftAccountStatus status) {
        return draftAccountRepository.saveAndFlush(DraftAccountEntity.builder()
            .businessUnit(seed.getBusinessUnit())
            .createdDate(seed.getCreatedDate())
            .submittedBy(seed.getSubmittedBy())
            .submittedByName(seed.getSubmittedByName())
            .account(seed.getAccount())
            .accountType(seed.getAccountType())
            .accountSnapshot(seed.getAccountSnapshot())
            .accountStatus(status)
            .accountStatusDate(seed.getCreatedDate())
            .timelineData("[]")
            .source(seed.getSource())
            .build());
    }

    protected DraftAccountEntity getDraftAccount(long draftAccountId) {
        return draftAccountRepository.findById(draftAccountId).orElseThrow();
    }

    protected static String withPaymentTermsEnforcement(String requestBody, String resultId) {
        return requestBody.replace(
            "\"default_days_in_jail\": 5",
            """
                "default_days_in_jail": 5,
                            "enforcements": [
                              {
                                "result_id": "%s"
                              }
                            ]
                """.formatted(resultId).stripIndent().trim()
        );
    }
}
