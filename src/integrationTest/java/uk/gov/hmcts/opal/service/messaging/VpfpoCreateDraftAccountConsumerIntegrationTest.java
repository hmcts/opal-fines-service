package uk.gov.hmcts.opal.service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Example;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserAuthenticationService;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserEnum;
import uk.gov.hmcts.opal.dto.DraftAccountMapping;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@DisplayName("VPFPO Create Draft Account Consumer Integration Test")
@Sql(scripts = "classpath:db/insertData/insert_into_vpfpo_draft_account_queue.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_vpfpo_draft_account_queue.sql", executionPhase = AFTER_TEST_CLASS)
@TestPropertySource(properties = {
    "opal.create-draft-account.service-bus.consumer-enabled=true",
    "launchdarkly.default-flag-values.release-1c-banking-interfaces=true"
})
public class VpfpoCreateDraftAccountConsumerIntegrationTest extends AbstractIntegrationTest {

    private static final short LJA_CODE = 31801;
    private static final short UNMAPPED_LJA_CODE = 31803;
    private static final short BUSINESS_UNIT_ID = 31901;
    private static final long ENFORCING_COURT_ID = 991032220001L;
    private static final long NEW_SOURCE_REFERENCE = 991032240010L;
    private static final long DUPLICATE_SOURCE_REFERENCE = 991032240001L;

    @Autowired
    private DraftAccountRepository draftAccountRepository;

    @Autowired
    private OpalLocalJusticeAreaRepository opalLocalJusticeAreaRepository;

    @Autowired
    private VpfpoCreateDraftAccountConsumer service;

    @MockitoBean
    private SystemUserAuthenticationService systemUserAuthenticationService;

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    @MockitoBean
    private LoggingService loggingService;

    @BeforeEach
    void stubSystemUserAuthentication() {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);

        doAnswer(invocation -> {
            var auth = userStateStub.getOpalJwtAuthenticationToken();
            SecurityContextHolder.getContext().setAuthentication(auth);
            return auth;
        }).when(systemUserAuthenticationService).setupAsSystemUser(SystemUserEnum.OPAL_SYSTEM_USER);
    }

    @AfterEach
    void cleanUpAfterTest() {
        try {
            draftAccountRepository.deleteAllInBatch(findDraftAccounts(NEW_SOURCE_REFERENCE));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_createsDraftAccountForValidPayload() {
        assertThat(draftAccountRepository.existsBySourceAndSourceReference(
            DraftAccountSource.VPFPO, NEW_SOURCE_REFERENCE)).isFalse();
        assertThat(opalLocalJusticeAreaRepository.findDraftAccountMappingByLjaCode(LJA_CODE))
            .contains(new DraftAccountMapping(BUSINESS_UNIT_ID, ENFORCING_COURT_ID));

        long initialCount = draftAccountRepository.count();
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        service.consume(validPayload());

        assertThat(draftAccountRepository.count()).isEqualTo(initialCount + 1);
        assertThat(findDraftAccounts(NEW_SOURCE_REFERENCE))
            .singleElement().satisfies(draft -> {
                assertThat(draft.getDraftAccountId()).isNotNull();
                assertThat(draft.getBusinessUnit().getBusinessUnitId()).isEqualTo(BUSINESS_UNIT_ID);
                assertThat(draft.getAccountStatus()).isEqualTo(DraftAccountStatus.SUBMITTED);
                assertThat(objectMapper.readTree(draft.getAccount()).path("enforcement_court_id").longValue())
                    .isEqualTo(ENFORCING_COURT_ID);
            });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraEpic("PO-7459")
    @JiraStory("PO-11857")
    void consumeRollsBackOnlyWhenPdplFlagIsEnabled(boolean enabled) {
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        if (enabled) {
            assertThatThrownBy(() -> service.consume(validPayload())).isInstanceOf(PdplLoggingException.class);
        } else {
            service.consume(validPayload());
        }

        verify(loggingService).personalDataAccessLogAsync(any());
        assertThat(findDraftAccounts(NEW_SOURCE_REFERENCE)).hasSize(enabled ? 0 : 1);
    }

    @Test
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsDuplicateWithoutChangingExistingDraft() {
        List<DraftAccountEntity> existingDrafts = findDraftAccounts(DUPLICATE_SOURCE_REFERENCE);
        assertThat(existingDrafts).hasSize(1);
        final DraftAccountEntity existing = existingDrafts.getFirst();
        final long initialCount = draftAccountRepository.count();

        service.consume(duplicatePayload());

        assertThat(draftAccountRepository.count()).isEqualTo(initialCount);
        assertThat(findDraftAccounts(DUPLICATE_SOURCE_REFERENCE)).singleElement().satisfies(draft -> {
            assertThat(draft.getBusinessUnit().getBusinessUnitId())
                .isEqualTo(existing.getBusinessUnit().getBusinessUnitId());
            assertThat(draft).usingRecursiveComparison().ignoringFields("businessUnit").isEqualTo(existing);
        });
    }

    @Test
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsPayloadWhenAccountIsMissing() {
        assertThat(opalLocalJusticeAreaRepository.findDraftAccountMappingByLjaCode(LJA_CODE))
            .contains(new DraftAccountMapping(BUSINESS_UNIT_ID, ENFORCING_COURT_ID));
        final long initialCount = draftAccountRepository.count();

        assertThatCode(() -> service.consume(payloadMissingAccount())).doesNotThrowAnyException();

        assertNoDraftCreated(initialCount);
    }

    @Test
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsPayloadWhenMappingIsMissing() {
        assertThat(opalLocalJusticeAreaRepository.findById(UNMAPPED_LJA_CODE)).isPresent();
        assertThat(opalLocalJusticeAreaRepository.findDraftAccountMappingByLjaCode(UNMAPPED_LJA_CODE)).isEmpty();
        final long initialCount = draftAccountRepository.count();

        service.consume(payloadWithoutMapping());

        assertNoDraftCreated(initialCount);
    }

    private void assertNoDraftCreated(long initialCount) {
        assertThat(draftAccountRepository.count()).isEqualTo(initialCount);
        assertThat(findDraftAccounts(NEW_SOURCE_REFERENCE)).isEmpty();
    }

    private List<DraftAccountEntity> findDraftAccounts(long sourceReference) {
        return draftAccountRepository.findAll(Example.of(DraftAccountEntity.builder()
            .source(DraftAccountSource.VPFPO).sourceReference(sourceReference).build()));
    }

    private String duplicatePayload() {
        ObjectNode payload = (ObjectNode) objectMapper.readTree(validPayload());
        payload.put("source_reference", DUPLICATE_SOURCE_REFERENCE);
        ((ObjectNode) payload.path("account").path("defendant")).put("surname", "Changed");
        return payload.toString();
    }

    private String payloadMissingAccount() {
        ObjectNode payload = (ObjectNode) objectMapper.readTree(validPayload());
        payload.remove("account");
        return payload.toString();
    }

    private String payloadWithoutMapping() {
        ObjectNode payload = (ObjectNode) objectMapper.readTree(validPayload());
        payload.put("business_unit_id", UNMAPPED_LJA_CODE);
        return payload.toString();
    }

    private String validPayload() {
        return """
            {
              "business_unit_id": %d,
              "account_type": "Fixed Penalty",
              "source": "VPFPO",
              "source_reference": %d,
              "account": {
                "account_type": "Fixed Penalty",
                "defendant_type": "adultOrYouthOnly",
                "originator_name": "VPFPO IT CTO",
                "originator_id": 9213,
                "originator_type": "FP",
                "prosecutor_case_reference": "VPFPO-IT-NEW",
                "payment_card_request": false,
                "account_sentence_date": "2026-11-01",
                "defendant": {
                  "company_flag": false,
                  "forenames": "Alex",
                  "surname": "Example",
                  "dob": "1980-01-02",
                  "address_line_1": "1 Example Street",
                  "post_code": "AB1 2CD"
                },
                "offences": [{
                  "date_of_sentence": "2026-11-01",
                  "offence_id": 10322001,
                  "impositions": [{"result_id": "VPFPI", "amount_imposed": 120.50, "amount_paid": 0}]
                }],
                "fp_ticket_detail": {"notice_number": "VPFPO-IT-NEW", "place_of_offence": "Example Road"},
                "payment_terms": {"payment_terms_type_code": "B"}
              }
            }
            """.formatted(LJA_CODE, NEW_SOURCE_REFERENCE);
    }
}
