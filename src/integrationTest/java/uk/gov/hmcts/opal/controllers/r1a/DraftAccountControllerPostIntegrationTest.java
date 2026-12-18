package uk.gov.hmcts.opal.controllers.r1a;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectBadRequest;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectBadRequestWithoutStatus;

import java.time.OffsetDateTime;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.SchemaPaths;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles("opal")
@Slf4j(topic = "opal.DraftAccountControllerPostIntegrationTest")
@DisplayName("DraftAccountControllerPostIntegrationTest")
class DraftAccountControllerPostIntegrationTest extends CommonDraftAccountControllerIntegrationTest {

    @Test
    @Transactional
    @DisplayName("Create draft account validates payment-term enforcement against Opal results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void createValidatesPaymentTermsEnforcementAgainstSelectedResults() throws Exception {
        seedConflictingEnforcementResults();
        String request = validCreateRequestBody();
        final long count = draftAccountRepository.count();
        String response = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "PRIS")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.account.payment_terms.enforcements[0].result_id").value("PRIS"))
            .andReturn().getResponse().getContentAsString();
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        long id = objectMapper.readTree(response).get("draft_account_id").asLong();
        assertEquals("PRIS", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/payment_terms/enforcements/0/result_id").asText());
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "NOENF")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id NOENF is not an enforcement result")));
        assertEquals(count + 1, draftAccountRepository.count());
    }

    @Test
    @Transactional
    @DisplayName("Create draft account validates impositions against Opal results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void postValidatesImpositionsAgainstOpalResults() throws Exception {
        seedConflictingImpositionResults();
        String request = validCreateRequestBody();
        final long count = draftAccountRepository.count();
        String response = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"OPIM\"")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.account.offences[0].impositions[0].result_id").value("OPIM"))
            .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(response).get("draft_account_id").asLong();
        assertEquals("OPIM", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/offences/0/impositions/0/result_id").asText());
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"LGIM\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id LGIM is not an imposition result")));
        assertEquals(count + 1, draftAccountRepository.count());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-11857")
    @JiraEpic("PO-2355")
    void submitDraftAccountRollsBackOnlyWhenPdplFlagIsEnabled(boolean enabled) throws Exception {
        setPdplReleaseEnabled(enabled);
        long countBefore = draftAccountRepository.count();
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        ResultActions result = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validPostRequestBody()));

        if (enabled) {
            result.andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
                .andExpect(jsonPath("$.account").doesNotExist());
        } else {
            result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.account").exists());
        }

        assertEquals(enabled ? countBefore : countBefore + 1, draftAccountRepository.count());
    }

    private String validRawJsonCreateRequestBody() {
        AddDraftAccountRequestDto dto = AddDraftAccountRequestDto.builder()
            .source(DraftAccountSource.MAC)
            .businessUnitId((short) 78)
            .account(validAccountJsonString())
            .accountType(DraftAccountType.FINE)
            .build();

        try {
            return objectMapper.writeValueAsString(dto);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize AddDraftAccountRequestDto", e);
        }
    }

    private String invalidLanguageRawJsonCreateRequestBody(String languageField) {
        AddDraftAccountRequestDto dto = AddDraftAccountRequestDto.builder()
            .source(DraftAccountSource.MAC)
            .businessUnitId((short) 78)
            .account(validAccountJsonStringWithDebtorLanguages()
                .replace("\"%s\": \"EN\"".formatted(languageField), "\"%s\": \"English\"".formatted(languageField)))
            .accountType(DraftAccountType.FINE)
            .build();

        try {
            return objectMapper.writeValueAsString(dto);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize AddDraftAccountRequestDto", e);
        }
    }

    private static String validAccountJsonStringWithDebtorLanguages() {
        return """
            {
              "account_type": "Fine",
              "defendant_type": "Adult",
              "originator_name": "%s",
              "originator_id": "%d",
              "originator_type": "NEW",
              "enforcement_court_id": 260000000048,
              "payment_card_request": true,
              "account_sentence_date": "2023-12-01",
              "defendant": {
                "company_flag": false,
                "surname": "LNAME",
                "address_line_1": "123 Main Street",
                "debtor_detail": {
                  "document_language": "EN",
                  "hearing_language": "EN"
                }
              },
              "offences": [],
              "payment_terms": {
                "payment_terms_type_code": "P",
                "effective_date": "2023-11-01",
                "instalment_period": "M",
                "lump_sum_amount": 1000.00,
                "instalment_amount": 200.00,
                "default_days_in_jail": 5
              }
            }
            """.formatted(VALID_FINE_ORIGINATOR_NAME, VALID_FINE_ORIGINATOR_ID);
    }

    private static String validAccountJsonString() {
        return """
            {
              "account_type": "Fine",
              "defendant_type": "Adult",
              "originator_name": "%s",
              "originator_id": "%d",
              "originator_type": "NEW",
              "enforcement_court_id": 260000000048,
              "payment_card_request": true,
              "account_sentence_date": "2023-12-01",
              "defendant": {
                "company_flag": false,
                "surname": "LNAME",
                "address_line_1": "123 Main Street"
              },
              "offences": [],
              "payment_terms": {
                "payment_terms_type_code": "P",
                "effective_date": "2023-11-01",
                "instalment_period": "M",
                "lump_sum_amount": 1000.00,
                "instalment_amount": 200.00,
                "default_days_in_jail": 5
              }
            }
            """.formatted(VALID_FINE_ORIGINATOR_NAME, VALID_FINE_ORIGINATOR_ID);
    }

    private static String validTimelineDataString() {
        return """
            [
              {
                "username": "johndoe123",
                "status": "Active",
                "status_date": "2023-11-01",
                "reason_text": "Valid reason"
              }
            ]
            """;
    }

    @Test
    @DisplayName("Create draft account - POST with valid request - Should return newly created account "
        + "[@PO-973, @PO-591]")
    @JiraStory("PO-973")
    @JiraStory("PO-591")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-5863")
    void testPostDraftAccount_permission() throws Exception {

        String validRequestBody = validRawJsonCreateRequestBody();

        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDraftAccount_permission: Response body:\n" + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isCreated())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.submitted_by").value("L078JG"))
            .andExpect(jsonPath("$.submitted_by_name").value("Pablo"))
            .andExpect(jsonPath("$.account_type").value("Fine"))
            .andExpect(jsonPath("$.account_status").value("Submitted"))
            .andExpect(jsonPath("$.account.defendant.surname")
                .value("LNAME"))
            .andExpect(jsonPath("$.account.originator_type").value("NEW"))
            .andExpect(jsonPath("$.timeline_data[0].username").value("L078JG"))
            .andExpect(jsonPath("$.timeline_data[0].status").value("Created"))
            .andExpect(jsonPath("$.timeline_data[0].status_date").value(TIMELINE_STATUS_DATE.toString()))
            .andExpect(jsonPath("$.timeline_data[0].reason_text").doesNotExist())
        ;
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Should ignore blank submitted_by_name")
    @JiraStory("PO-691")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-5853")
    void shouldIgnoreBlankSubmittedByName() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"submitted_by_name\": \"John\"", "\"submitted_by_name\": \"\"");
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Should ignore blank submitted_by")
    @JiraStory("PO-691")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-5864")
    void shouldIgnoreBlankSubmittedBy() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"submitted_by\": \"BUUID1\"", "\"submitted_by\": \"\"");
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Should return 400 when account_type is blank")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5860")
    void shouldReturn400WhenAccountTypeIsBlank() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"account_type\": \"Fine\"", "\"account_type\": \"\"");
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 400 when originator_type is missing")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5865")
    void shouldReturn400WhenOriginatorTypeIsMissing() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"originator_type\": \"NEW\",", "");

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 400 when timeline_data is supplied")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-7578")
    void shouldReturn400WhenTimelineDataIsSupplied() throws Exception {
        String request = validCreateRequestBody()
            .replace(
                "\"business_unit_id\": 78,",
                "\"timeline_data\": " + validTimelineDataString().trim()
                    + ",\n              \"business_unit_id\": 78,"
            );

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Should return 400 when originator_type is blank")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5855")
    void shouldReturn400WhenOriginatorTypeIsBlank() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"originator_type\": \"NEW\"", "\"originator_type\": \"\"");

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Should return 400 when originator_type has invalid value")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5852")
    void shouldReturn400WhenOriginatorTypeIsInvalid() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"originator_type\": \"NEW\"", "\"originator_type\": \"ABC\"");

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 400 when document language is set to English")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5862")
    void shouldReturn400WhenDocumentLanguageIsEnglish() throws Exception {
        String request = invalidLanguageRawJsonCreateRequestBody("document_language");
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                "The request does not conform to the required JSON schema",
                "https://hmcts.gov.uk/problems/json-schema-validation"
            ));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Should return 400 when hearing language is set to English")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5856")
    void shouldReturn400WhenHearingLanguageIsEnglish() throws Exception {
        String request = invalidLanguageRawJsonCreateRequestBody("hearing_language");
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                "The request does not conform to the required JSON schema",
                "https://hmcts.gov.uk/problems/json-schema-validation"
            ));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 when reference validation fails and leave data unchanged")
    @JiraStory("PO-973")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-9388")
    void shouldReturn400WhenReferenceValidationFailsAndLeaveExistingDataUnchanged() throws Exception {
        DraftAccountEntity before = getDraftAccount(5L);
        long countBefore = draftAccountRepository.count();

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidReferenceCreateRequestBody()))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedReferenceValidationErrorMessage(),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));

        DraftAccountEntity after = getDraftAccount(5L);

        assertEquals(countBefore, draftAccountRepository.count());
        assertEquals(before.getAccount(), after.getAccount());
        assertEquals(before.getAccountStatus(), after.getAccountStatus());
        assertEquals(before.getVersionNumber(), after.getVersionNumber());
        assertEquals(before.getAccountId(), after.getAccountId());
        assertEquals(before.getAccountNumber(), after.getAccountNumber());
        assertEquals(before.getStatusMessage(), after.getStatusMessage());
        assertEquals(before.getSubmittedBy(), after.getSubmittedBy());
        assertEquals(before.getSubmittedByName(), after.getSubmittedByName());
        assertEquals(before.getValidatedBy(), after.getValidatedBy());
        assertEquals(before.getValidatedByName(), after.getValidatedByName());
        assertEquals(before.getAccountSnapshot(), after.getAccountSnapshot());
        assertEquals(before.getTimelineData(), after.getTimelineData());
    }

    @Test
    @DisplayName("PO-5742: Create draft account - Should reject TFO fine originator from prosecutors")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11254")
    void shouldRejectTfoFineOriginatorWhenItUsesProsecutorReferenceData() throws Exception {
        String request = createRequestBody("Fine", "TFO", VALID_PROSECUTOR_ORIGINATOR_ID,
            VALID_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: local justice area id 9210 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-5742: Create draft account - Should reject NEW confiscation originator from prosecutors")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11251")
    void shouldRejectNewConfiscationOriginatorWhenItUsesProsecutorReferenceData() throws Exception {
        String request = createRequestBody("Confiscation", "NEW", VALID_PROSECUTOR_ORIGINATOR_ID,
            VALID_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: local justice area id 9210 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("PO-5742: Create draft account - Should reject NEW conditional caution originator from LJA data")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11266")
    void shouldRejectNewConditionalCautionOriginatorWhenItUsesLocalJusticeAreaReferenceData() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", VALID_FINE_ORIGINATOR_ID,
            VALID_FINE_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: prosecutor id 32001 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-5742: Create draft account - Should reject conditional caution prosecutor name mismatch")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11264")
    void shouldRejectConditionalCautionOriginatorWhenProsecutorNameDoesNotMatch() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", VALID_PROSECUTOR_ORIGINATOR_ID,
            LEGACY_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError(
                    "$.originator_name: originator name 'Legacy Draft Account Validation Prosecutor' does not "
                        + "match prosecutor name 'Draft Account Validation Prosecutor' for id 9210"
                ),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_rejectsProsecutorFoundOnlyInLegacyTable() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", LEGACY_ONLY_PROSECUTOR_ORIGINATOR_ID,
            LEGACY_ONLY_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: prosecutor id 9211 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"));
    }

    @Test
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_acceptsProsecutorFoundOnlyInOpalTable() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", OPAL_ONLY_PROSECUTOR_ORIGINATOR_ID,
            OPAL_ONLY_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("PO-5742: Create draft fixed penalty account - Should reject TFO originator from LJA data")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11269")
    void shouldRejectTfoFixedPenaltyOriginatorWhenItUsesLocalJusticeAreaReferenceData() throws Exception {
        String request = fixedPenaltyCreateRequestBody("TFO", VALID_FINE_ORIGINATOR_ID, VALID_FINE_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: prosecutor id 32001 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @Sql(
        scripts = "classpath:db/insertData/insert_into_prosecutors.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Sql(
        scripts = "classpath:db/deleteData/delete_from_prosecutors.sql",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD
    )
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createAndGetDraftAccount_preservesAlphanumericOpalProsecutorCode() throws Exception {
        ResultActions create = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(fixedPenaltyCreateRequestBody("FP", "001X", "Alphanumeric Prosecutor")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.account.originator_id").value("001X"));

        long draftAccountId = new JSONObject(create.andReturn().getResponse().getContentAsString())
            .getLong("draft_account_id");

        mockMvc.perform(get(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.account.originator_id").value("001X"));
    }

    @Test
    @DisplayName("PO-5742: Create draft account - Should reject unsupported NEW fixed penalty combination")
    @JiraStory("PO-5742")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11257")
    void shouldRejectUnsupportedNewFixedPenaltyOriginatorCombination() throws Exception {
        String request = createRequestBody("Fixed Penalty", "NEW", VALID_PROSECUTOR_ORIGINATOR_ID,
            VALID_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError(
                    "$.originator_type: unsupported originator/account type combination: originator_type NEW, "
                        + "account_type Fixed Penalty"
                ),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 when imposition result is not an imposition")
    @JiraStory("PO-5747")
    @JiraEpic("PO-5741")
    void shouldReturn400WhenImpositionResultIsNotAnImposition() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(nonImpositionResultCreateRequestBody()))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Bad Request"))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/invalid-reference-validation"))
            .andExpect(jsonPath("$.detail").value(containsString("$.offences[0].impositions[0].result_id")))
            .andExpect(jsonPath("$.detail").value(containsString("result id COLLO is not an imposition result")));
    }

    @Test
    @DisplayName("Create draft account - Should accept a valid major creditor id for an Any result rule")
    @JiraStory("PO-5750")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11260")
    void shouldCreateDraftAccountWhenMajorCreditorResolvesForAnyRule() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequestForResultAndMajor("FCOMP", 780000000041L)))
            .andExpect(status().isCreated());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Create draft account - Should return 400 when major creditor id is for another business unit")
    @JiraStory("PO-5750")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11250")
    void shouldReturn400WhenMajorCreditorDoesNotResolveForBusinessUnitOnPost() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequestForResultAndMajor("FCOMP", 770000000105L)))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedMajorCreditorRuleErrorMessage(770000000105L, (short) 78, "Any"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 when an Any result has neither major nor minor creditor")
    @JiraStory("PO-5750")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11263")
    void shouldReturn400WhenMinorCreditorIsMissingForAnyRuleOnPost() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequestForResult("FCOMP")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedMissingMinorCreditorErrorMessage("Any"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 when no central fund creditor account exists")
    @JiraStory("PO-5750")
    @JiraEpic("PO-8248")
    @Sql(
        scripts = "classpath:db/deleteData/delete_from_central_fund_creditor_account.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Sql(
        scripts = "classpath:db/insertData/insert_into_central_fund_creditor_account.sql",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD
    )
    @JiraTestKey("PO-11258")
    void shouldReturn400WhenCentralFundAccountIsMissingOnPost() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequestForResult("FO")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedMissingCentralFundErrorMessage((short) 78),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Create draft account - Should return 400 when payment term enforcement result is missing")
    @JiraStory("PO-5752")
    @JiraEpic("PO-8248")
    @Sql(
        scripts = "classpath:db/deleteData/delete_from_results_collo.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Transactional
    @JiraTestKey("PO-11252")
    void shouldReturn400WhenPaymentTermEnforcementResultIsMissing() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(validCreateRequestBody(), "COLLO")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedPaymentTermsEnforcementValidationErrorMessage("COLLO does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 when enforcement court does not exist")
    @JiraStory("PO-5745")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11253")
    void shouldReturn400WhenEnforcementCourtDoesNotExist() throws Exception {
        long countBefore = draftAccountRepository.count();

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidEnforcementCourtCreateRequestBody()))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedEnforcementCourtValidationErrorMessage(),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));

        assertEquals(countBefore, draftAccountRepository.count());
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Create draft account - Should return 400 when payment term enforcement result is not an enforcement")
    @JiraStory("PO-5752")
    @JiraEpic("PO-8248")
    @Sql(
        scripts = "classpath:db/insertData/insert_into_results_collo_non_enforcement.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Transactional
    @JiraTestKey("PO-11265")
    void shouldReturn400WhenPaymentTermEnforcementResultIsNotAnEnforcement() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(validCreateRequestBody(), "COLLO")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedPaymentTermsEnforcementValidationErrorMessage("COLLO is not an enforcement result"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Create draft account - Should return 400 when payment term enforcement result is inactive")
    @JiraStory("PO-5752")
    @JiraEpic("PO-8248")
    @Sql(
        scripts = "classpath:db/insertData/insert_into_results_collo_inactive.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Transactional
    @JiraTestKey("PO-11259")
    void shouldReturn400WhenPaymentTermEnforcementResultIsInactive() throws Exception {
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(validCreateRequestBody(), "COLLO")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                expectedPaymentTermsEnforcementValidationErrorMessage("COLLO is not an active result"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("PO-5746: Create draft account - Should return 400 for an invalid offence ID")
    @JiraStory("PO-5746")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-11255")
    void shouldReturn400WhenOffenceIdIsInvalid() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"offence_id\": 35014", "\"offence_id\": 999998");

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequestWithoutStatus(
                """
                Draft account reference validation failed with 1 error(s):
                 - account.offences[0].offence_id: offence id 999998 does not exist
                """.stripIndent().stripTrailing(),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"
            ));
    }

    @Test
    @DisplayName("Post draft account - Should Return 201 For Offences Belonging To The Same Business Unit")
    @JiraStory("PO-5746")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11261")
    void testPostDraftAccount_accepted_offence_for_business_unit() throws Exception {
        long countBefore = draftAccountRepository.count();
        String request = validCreateRequestBody();

        ResultActions result = mockMvc.perform(post(URL_BASE)
                .header("authorization", userStateStub.getBearerToken())
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)).andDo(print());

        String responseBody = result.andReturn().getResponse().getContentAsString();
        JSONObject responseJson = new JSONObject(responseBody);
        long draftAccountId = responseJson.getLong("draft_account_id");

        result.andExpect(status().isCreated()).andExpect(content()
            .contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.draft_account_id").isNumber())
            .andExpect(jsonPath("$.business_unit_id").value(78))
            .andExpect(jsonPath("$.account.offences[0].offence_id").value(35014))
            .andExpect(jsonPath("$.account.offences[0].business_unit_id").value(78));

        assertEquals(countBefore + 1, draftAccountRepository.count());
        assertEquals(Short.valueOf((short) 78), getDraftAccount(draftAccountId).getBusinessUnit().getBusinessUnitId());
    }

    @Test
    @DisplayName("Post draft account - Should Return 400 For Offences Belonging To Another Business Unit")
    @JiraStory("PO-5746")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-11256")
    void testPostDraftAccount_reject_offence_for_another_business_unit() throws Exception {
        String request = validCreateRequestBody()
            .replace("\"business_unit_id\": 78", "\"business_unit_id\": 65")
            .replace("\"offence_id\": 35014", "\"offence_id\": 999999");

        ResultActions result = mockMvc.perform(post(URL_BASE)
            .header("authorization", userStateStub.getBearerToken())
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .contentType(MediaType.APPLICATION_JSON)
            .content(request));

        result.andExpect(status().isBadRequest()).andExpect(expectBadRequestWithoutStatus("""
                Draft account reference validation failed with 1 error(s):
                 - account.offences[0].offence_id: offence id 999999 does not exist
                """.stripIndent().stripTrailing(),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"));
    }

    @Test
    @DisplayName("Create draft account - Should return 400 Bad Request [@PO-973, @PO-691]")
    @JiraStory("PO-973")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5861")
    void testPostDraftAccount_trap400Response() throws Exception {
        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .header("authorization", userStateStub.getBearerToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content(invalidCreateRequestBody()));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDraftAccount_trap400Response: Response body:\n" + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(expectBadRequest(
                "Request contains unexpected additional properties: account_create_request",
                "https://hmcts.gov.uk/problems/json-schema-validation"
            ));
    }

    @ParameterizedTest
    @ValueSource(strings = {"submitted_by", "submitted_by_name"})
    @DisplayName("Create draft account - Should allow token-derived fields during frontend compatibility period")
    @JiraStory("PO-2461")
    @JiraEpic("PO-2219")
    @JiraTestKey(value = "PO-11267", name = "[1] propertyName = \"submitted_by\"")
    @JiraTestKey(value = "PO-11268", name = "[2] propertyName = \"submitted_by_name\"")
    void testPostDraftAccount_tokenDerivedFieldIsSupplied(String propertyName) {
        String request = validCreateRequestBody().replace(
            "\"business_unit_id\": 78,",
            "\"business_unit_id\": 78,\n"
                + "              \"%s\": \"client-user\",".formatted(propertyName)
        );

        assertDoesNotThrow(() ->
            jsonSchemaValidationService.validateOrError(request, SchemaPaths.ADD_DRAFT_ACCOUNT_REQUEST));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Create draft account - Should allow top-level field during frontend compatibility period")
    @JiraStory("PO-2461")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-11262")
    void testPostDraftAccount_undocumentedTopLevelFieldIsSupplied() {
        String propertyName = "undocumented_client_field";
        String request = validCreateRequestBody().replace(
            "\"business_unit_id\": 78,",
            "\"business_unit_id\": 78,\n"
                + "              \"%s\": \"client-value\",".formatted(propertyName)
        );

        assertDoesNotThrow(() ->
            jsonSchemaValidationService.validateOrError(request, SchemaPaths.ADD_DRAFT_ACCOUNT_REQUEST));
    }

    @Test
    @DisplayName("Create draft account - user with no permission [@PO-973, @PO-827]")
    @JiraStory("PO-973")
    @JiraStory("PO-827")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5857")
    void testPostDraftAccount_trap403Response_noPermission() throws Exception {

        String validRequestBody = validCreateRequestBody();
        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDraftAccount_trap403Response_noPermission: Response body:\n"
            + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.detail").value(
                "You do not have permission to access this resource"))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/forbidden"));
    }

    @Test
    @DisplayName("Create draft account - user with wrong permission [@PO-973, @PO-827]")
    @JiraStory("PO-973")
    @JiraStory("PO-827")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5854")
    void testPostDraftAccount_trap403Response_wrongPermission() throws Exception {

        String validRequestBody = validCreateRequestBody();

        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDraftAccount_trap403Response_wrongPermission: Response body:\n"
            + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.detail").value(
                "You do not have permission to access this resource"))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/forbidden"));
    }

    @Test
    @DisplayName("Create draft account - user with wrong permission (correct permission, wrong business unit)")
    @JiraStory("PO-973")
    @JiraStory("PO-827")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5858")
    void testPostDraftAccount_trap403Response_wrongBusinessUnitPermission() throws Exception {

        String validRequestBody = validCreateRequestBody();

        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDraftAccount_trap403Response_wrongPermission: Response body:\n"
            + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.detail").value(
                "You do not have permission to access this resource"))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/forbidden"));
    }

    @Test
    @DisplayName("Create draft account - Should create and call PDPLLoggingService")
    @JiraStory("PO-2357")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5859")
    void testPostDraftAccount_success_and_pdplServiceCalled() throws Exception {

        // arrange: request body from your helper
        String validRequestBody = validPostRequestBody(); // reuse your helper

        // act: perform POST
        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .header("X-User-IP", "192.168.1.100")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody));

        // assert response (controller returned 201 in your run)
        resultActions.andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

        String responseBody = resultActions.andReturn()
            .getResponse()
            .getContentAsString();

        JSONObject responseJson = new JSONObject(responseBody);

        String draftAccountID = responseJson.getString("draft_account_id");
        assertNotNull(draftAccountID);
        log.info("Draft account created successfully with id: " + draftAccountID);

        // verify PDPLLoggingService was called with a DraftAccountEntity
        ArgumentCaptor<PersonalDataProcessingLogDetails> captor = ArgumentCaptor.forClass(
            PersonalDataProcessingLogDetails.class);

        verify(loggingService, times(2)).personalDataAccessLogAsync(captor.capture());

        PersonalDataProcessingLogDetails pdpl = captor.getValue();
        assertNotNull(pdpl);

        assertNotNull(pdpl.getCreatedBy());
        assertEquals("500000000", pdpl.getCreatedBy().getIdentifier()); // adapt to your ParticipantIdentifier API

        assertEquals("Submit Draft Account - Minor Creditor", pdpl.getBusinessIdentifier());

        OffsetDateTime createdAt = pdpl.getCreatedAt();
        assertNotNull(createdAt);

        assertEquals(PersonalDataProcessingCategory.COLLECTION, pdpl.getCategory()); // adapt to expected enum

        assertNull(pdpl.getRecipient());

        List<ParticipantIdentifier> individuals = pdpl.getIndividuals();
        assertNotNull(individuals);
        assertEquals(1, individuals.size());
        assertEquals(draftAccountID, individuals.getFirst().getIdentifier());
    }

    @Test
    @DisplayName("Create draft fixed penalty account - Should create when time of issue is null")
    @JiraStory("PO-6451")
    @JiraEpic("PO-855")
    @JiraTestKey("PO-7576")
    void testPostDraftFPAccount_time_of_issue_null() throws Exception {
        JSONObject body = new JSONObject(validFPPostRequestBody());
        String validRequestBody = body.toString();

        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
                                                          .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                                                          .header("authorization", userStateStub.getBearerToken())
                                                          .header("If-Match", "0")
                                                          .contentType(MediaType.APPLICATION_JSON)
                                                          .content(validRequestBody));
        log.info(":testPostDraftFPAccount_time_of_issue_null: Response body:\n" + resultActions
            .andReturn().getResponse().getContentAsString());

        resultActions.andExpect(status().isCreated());
        resultActions.andExpect(jsonPath("$.account_type").value("Fixed Penalty"))
            .andExpect(jsonPath("$.account.fp_ticket_details.time_of_issue").doesNotExist());

    }

    @Test
    @DisplayName("Create draft fixed penalty account - Should not create when time of issue is invalid")
    @JiraStory("PO-6451")
    @JiraEpic("PO-855")
    @JiraTestKey("PO-7577")
    void testPostDraftFPAccount_time_of_issue_invalid() throws Exception {
        JSONObject body = new JSONObject(validFPPostRequestBody());

        body.getJSONObject("account")
            .getJSONObject("fp_ticket_detail")
            .put("time_of_issue", "invalid-date-time-format");

        String validRequestBody = body.toString();

        ResultActions resultActions = mockMvc.perform(post(URL_BASE)
                                                          .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                                                          .header("authorization", userStateStub.getBearerToken())
                                                          .header("If-Match", "0")
                                                          .contentType(MediaType.APPLICATION_JSON)
                                                          .content(validRequestBody));
        log.info(":testPostDraftFPAccount_time_of_issue_invalid Response body:\n" + resultActions
            .andReturn()
            .getResponse()
            .getContentAsString());
        resultActions.andExpect(status().isBadRequest());

    }

    private static String validCreateRequestBody() {
        return """
            {
              "source": "MAC",
              "business_unit_id": 78,
              "account": {
                "account_type": "Fine",
                "defendant_type": "Adult",
                "originator_name": "%s",
                "originator_id": "%d",
                "originator_type": "NEW",
                "enforcement_court_id": 260000000048,
                "collection_order_made": true,
                "collection_order_made_today": false,
                "payment_card_request": true,
                "account_sentence_date": "2023-12-01",
                "defendant": {
                  "company_flag": false,
                  "title": "Mr",
                  "surname": "LNAME",
                  "forenames": "John",
                  "dob": "1985-04-15",
                  "address_line_1": "123 Elm Street",
                  "address_line_2": "Suite 45",
                  "post_code": "AB1 2CD",
                  "telephone_number_home": "0123456789",
                  "telephone_number_mobile": "07712345678",
                  "email_address_1": "john.doe@example.com",
                  "national_insurance_number": "AB123456C",
                  "nationality_1": "British",
                  "occupation": "Engineer",
                  "debtor_detail": {
                    "document_language": "EN",
                    "hearing_language": "EN",
                    "vehicle_make": "Toyota",
                    "vehicle_registration_mark": "ABC123",
                    "aliases": [
                      {
                        "alias_forenames": "Jon",
                        "alias_surname": "Smith"
                      }
                    ]
                  }
                },
                "offences": [
                  {
                    "date_of_sentence": "2023-11-15",
                    "imposing_court_id": 260000000048,
                    "offence_id": 35014,
                    "impositions": [
                      {
                        "result_id": "FO",
                        "amount_imposed": 500.00,
                        "amount_paid": 200.00,
                        "major_creditor_id": null
                      }
                    ],
                    "business_unit_id": "78"
                  }
                ],
                "payment_terms": {
                  "payment_terms_type_code": "P",
                  "effective_date": "2023-11-01",
                  "instalment_period": "M",
                  "lump_sum_amount": 1000.00,
                  "instalment_amount": 200.00,
                  "default_days_in_jail": 5
                },
                "account_notes": [
                  {
                    "account_note_serial": 1,
                    "account_note_text": "Defendant requested an installment plan.",
                    "note_type": "AC"
                  }
                ]
              },
              "account_type": "Fine",
              "account_status": "Submitted",
              "version": 0
            }""".formatted(VALID_FINE_ORIGINATOR_NAME, VALID_FINE_ORIGINATOR_ID);
    }

    private static String nonImpositionResultCreateRequestBody() {
        return validCreateRequestBody()
            .replace("\"result_id\": \"FO\"", "\"result_id\": \"COLLO\"");
    }

    private static String invalidReferenceCreateRequestBody() {
        return validCreateRequestBody()
            .replace("\"originator_id\": \"" + VALID_FINE_ORIGINATOR_ID + "\"", "\"originator_id\": \"999995\"")
            .replace("\"enforcement_court_id\": 260000000048", "\"enforcement_court_id\": 999999")
            .replace("\"offence_id\": 35014", "\"offence_id\": 999998")
            .replace("\"imposing_court_id\": 260000000048", "\"imposing_court_id\": 999997")
            .replace("\"result_id\": \"FO\"", "\"result_id\": \"NOT-A-RESULT\"")
            .replace("\"major_creditor_id\": null", "\"major_creditor_id\": 999996");
    }

    private static String invalidEnforcementCourtCreateRequestBody() {
        return validCreateRequestBody()
            .replace("\"enforcement_court_id\": 260000000048", "\"enforcement_court_id\": 999999");
    }

    private static String expectedReferenceValidationErrorMessage() {
        return """
            Draft account reference validation failed with 5 error(s):
             - account.enforcement_court_id: court id 999999 does not exist
             - account.offences[0].offence_id: offence id 999998 does not exist
             - $.offences[0].imposing_court_id: court id 999997 does not exist
             - $.offences[0].impositions[0].result_id: result id NOT-A-RESULT does not exist
             - $.originator_id: local justice area id 999995 does not exist
            """.stripIndent().stripTrailing();
    }

    private static String expectedPaymentTermsEnforcementValidationErrorMessage(String resultError) {
        return """
            Draft account reference validation failed with 1 error(s):
             - $.payment_terms.enforcements[0].result_id: result id %s
            """.formatted(resultError).stripIndent().stripTrailing();
    }

    private static String createRequestForResult(String resultId) {
        return validCreateRequestBody().replace("\"result_id\": \"FO\"", "\"result_id\": \"" + resultId + "\"");
    }

    private static String createRequestForResultAndMajor(String resultId, long majorCreditorId) {
        return createRequestForResult(resultId)
            .replace("\"major_creditor_id\": null", "\"major_creditor_id\": " + majorCreditorId);
    }

    private static String expectedMajorCreditorRuleErrorMessage(long majorCreditorId, short businessUnitId,
                                                                String ruleLabel) {
        return (
            "Draft account reference validation failed with 1 error(s):\n"
                + " - $.offences[0].impositions[0].major_creditor_id: major creditor id %s is not valid for "
                + "business unit %s and result creditor rule %s"
        ).formatted(majorCreditorId, businessUnitId, ruleLabel);
    }

    private static String expectedMissingMinorCreditorErrorMessage(String ruleLabel) {
        return (
            "Draft account reference validation failed with 1 error(s):\n"
                + " - $.offences[0].impositions[0].minor_creditor: a minor creditor or valid major creditor id "
                + "is required for result creditor rule %s"
        ).formatted(ruleLabel);
    }

    private static String expectedMissingCentralFundErrorMessage(short businessUnitId) {
        return (
            "Draft account reference validation failed with 1 error(s):\n"
                + " - $.offences[0].impositions[0].major_creditor_id: no central fund creditor account exists "
                + "for business unit %s"
        ).formatted(businessUnitId);
    }

    private static String expectedSingleReferenceValidationError(String detail) {
        return """
            Draft account reference validation failed with 1 error(s):
             - %s
            """.formatted(detail).stripIndent().stripTrailing();
    }

    private static String expectedEnforcementCourtValidationErrorMessage() {
        return """
            Draft account reference validation failed with 1 error(s):
             - account.enforcement_court_id: court id 999999 does not exist
            """.stripIndent().stripTrailing();
    }

    private static String invalidCreateRequestBody() {
        return """
            {
             "invalid_field": "This field shouldn't be here",
             "account": {
                "account_create_request": {
                "defendant": {
                    "company_name": "Company ABC",
                    "surname": "LNAME",
                    "fornames": "FNAME",
                    "dob": "2000-01-01"
                },
             "account": {
                "account_type": "Invalid"
             }
            }
            },
                "business_unit_id": 1
            }""";
    }

    private String validPostRequestBody() {
        return """
            {
              "source": "MAC",
              "business_unit_id": 78,
              "account": {
                "account_type": "Fine",
                "defendant_type": "adultOrYouthOnly",
                "originator_name": "%s",
                "originator_id": "%d",
                "originator_type": "NEW",
                "prosecutor_case_reference": null,
                "enforcement_court_id": 260000000048,
                "collection_order_made": null,
                "collection_order_made_today": null,
                "collection_order_date": null,
                "suspended_committal_date": null,
                "payment_card_request": false,
                "account_sentence_date": "2025-10-01",
                "defendant": {
                  "company_flag": false,
                  "title": null,
                  "surname": "Smith",
                  "company_name": null,
                  "forenames": "John",
                  "dob": "1985-07-20",
                  "address_line_1": "1 Justice Road",
                  "address_line_2": null,
                  "address_line_3": null,
                  "address_line_4": null,
                  "address_line_5": null,
                  "post_code": "AB1 2CD",
                  "telephone_number_home": null,
                  "telephone_number_business": null,
                  "telephone_number_mobile": "07123456789",
                  "email_address_1": "john.smith@example.com",
                  "email_address_2": null,
                  "national_insurance_number": "QQ123456C",
                  "driving_licence_number": null,
                  "pnc_id": null,
                  "nationality_1": "British",
                  "nationality_2": null,
                  "ethnicity_self_defined": null,
                  "ethnicity_observed": null,
                  "cro_number": null,
                  "occupation": "Engineer",
                  "gender": "M",
                  "custody_status": null,
                  "prison_number": null,
                  "interpreter_lang": null,
                  "debtor_detail": null,
                  "parent_guardian": null
                },
                "offences": [
                  {
                    "date_of_sentence": "2025-10-01",
                    "imposing_court_id": 260000000048,
                    "offence_id": 35014,
                    "impositions": [
                      {
                        "result_id": "FO",
                        "amount_imposed": 100.00,
                        "amount_paid": 0.00,
                        "major_creditor_id": null,
                        "minor_creditor": {
                          "company_flag": false,
                          "title": null,
                          "company_name": null,
                          "surname": "Minor",
                          "forenames": "Alice",
                          "dob": "2010-05-05",
                          "address_line_1": "5 Minor St",
                          "address_line_2": null,
                          "address_line_3": null,
                          "address_line_4": null,
                          "address_line_5": null,
                          "post_code": "MN1 2OP",
                          "telephone": null,
                          "email_address": null,
                          "payout_hold": false,
                          "pay_by_bacs": false,
                          "bank_account_type": null,
                          "bank_sort_code": null,
                          "bank_account_number": null,
                          "bank_account_name": null,
                          "bank_account_ref": null
                        }
                      }
                    ]
                  }
                ],
                "fp_ticket_detail": null,
                "payment_terms": {
                  "payment_terms_type_code": "B",
                  "effective_date": null,
                  "instalment_period": null,
                  "lump_sum_amount": null,
                  "instalment_amount": null,
                  "default_days_in_jail": null,
                  "enforcements": null
                },
                "account_notes": null
              },
              "account_type": "Fine"
            }

            """.formatted(VALID_FINE_ORIGINATOR_NAME, VALID_FINE_ORIGINATOR_ID);
    }

    private String createRequestBody(String accountType, String originatorType, long originatorId,
                                     String originatorName) {
        return validCreateRequestBody()
            .replace("\"account_type\": \"Fine\"", "\"account_type\": \"" + accountType + "\"")
            .replace("\"originator_type\": \"NEW\"", "\"originator_type\": \"" + originatorType + "\"")
            .replace("\"originator_name\": \"" + VALID_FINE_ORIGINATOR_NAME + "\"",
                "\"originator_name\": \"" + originatorName + "\"")
            .replace("\"originator_id\": \"" + VALID_FINE_ORIGINATOR_ID + "\"",
                "\"originator_id\": \"" + originatorId + "\"");
    }

    private String fixedPenaltyCreateRequestBody(String originatorType, long originatorId, String originatorName) {
        return fixedPenaltyCreateRequestBody(originatorType, Long.toString(originatorId), originatorName);
    }

    private String fixedPenaltyCreateRequestBody(String originatorType, String originatorId, String originatorName) {
        return validFPPostRequestBody()
            .replace("\"originator_type\":\"FP\"", "\"originator_type\":\"" + originatorType + "\"")
            .replace("\"originator_name\":\"" + VALID_PROSECUTOR_ORIGINATOR_NAME + "\"",
                "\"originator_name\":\"" + originatorName + "\"")
            .replace("\"originator_id\":\"" + VALID_PROSECUTOR_ORIGINATOR_ID + "\"",
                "\"originator_id\":\"" + originatorId + "\"");
    }

    private String validFPPostRequestBody() {
        return """
            {
               "source":"MAC",
               "business_unit_id":77,
               "account":{
                  "account_type":"Fixed Penalty",
                  "defendant_type":"adultOrYouthOnly",
                  "originator_name":"%s",
                  "originator_id":"%d",
                  "originator_type":"FP",
                  "prosecutor_case_reference":null,
                  "enforcement_court_id":770000000021,
                  "collection_order_made":null,
                  "collection_order_made_today":null,
                  "collection_order_date":null,
                  "suspended_committal_date":null,
                  "payment_card_request":null,
                  "account_sentence_date":"2026-06-02",
                  "defendant":{
                     "company_flag":false,
                     "title":"Mr",
                     "surname":"LNAME",
                     "forenames":"fname",
                     "company_name":null,
                     "dob":null,
                     "address_line_1":"addr",
                     "address_line_2":null,
                     "address_line_3":null,
                     "address_line_4":null,
                     "address_line_5":null,
                     "post_code":null,
                     "telephone_number_home":null,
                     "telephone_number_business":null,
                     "telephone_number_mobile":null,
                     "email_address_1":null,
                     "email_address_2":null,
                     "national_insurance_number":null,
                     "driving_licence_number":null,
                     "pnc_id":null,
                     "nationality_1":null,
                     "nationality_2":null,
                     "ethnicity_self_defined":null,
                     "ethnicity_observed":null,
                     "cro_number":null,
                     "occupation":null,
                     "gender":null,
                     "custody_status":null,
                     "prison_number":null,
                     "interpreter_lang":null,
                     "debtor_detail":{
                        "vehicle_make":null,
                        "vehicle_registration_mark":null,
                        "document_language":null,
                        "hearing_language":null,
                        "employee_reference":null,
                        "employer_company_name":null,
                        "employer_address_line_1":null,
                        "employer_address_line_2":null,
                        "employer_address_line_3":null,
                        "employer_address_line_4":null,
                        "employer_address_line_5":null,
                        "employer_post_code":null,
                        "employer_telephone_number":null,
                        "employer_email_address":null,
                        "aliases":null
                     },
                     "parent_guardian":null
                  },
                  "offences":[
                     {
                        "date_of_sentence":"2026-06-02",
                        "imposing_court_id":null,
                        "offence_id":33369,
                        "impositions":[
                           {
                              "result_id":"FO",
                              "amount_imposed":1000,
                              "amount_paid":0,
                              "major_creditor_id":null,
                              "minor_creditor":null
                           }
                        ]
                     }
                  ],
                  "fp_ticket_detail":{
                     "notice_number":"TEST123",
                     "time_of_issue":null,
                     "place_of_offence":"town 123"
                  },
                  "payment_terms":{
                     "payment_terms_type_code":"B",
                     "effective_date":null,
                     "instalment_period":null,
                     "lump_sum_amount":null,
                     "instalment_amount":null,
                     "default_days_in_jail":null,
                     "enforcements":null
                  },
                  "account_notes":null
               },
               "account_type":"Fixed Penalty",
               "account_status":"Submitted"
            }
            """.formatted(VALID_PROSECUTOR_ORIGINATOR_NAME, VALID_PROSECUTOR_ORIGINATOR_ID);
    }

}
