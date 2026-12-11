package uk.gov.hmcts.opal.controllers.r1a;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectBadRequestWithoutStatus;

import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaEntity;
import uk.gov.hmcts.opal.entity.LocalJusticeAreaLegacyEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"legacy"})
@Slf4j(topic = "opal.LegacyDraftAccountIntegrationTest")
@DisplayName("DraftAccountController Integration Tests (LEGACY)")
@TestPropertySource(properties = {
    "launchdarkly.default-flag-values.release-1a=true"
})
public class LegacyDraftAccountIntegrationTest extends CommonDraftAccountControllerIntegrationTest {

    @Test
    @Transactional
    @Sql(scripts = "classpath:db/insertData/insert_into_local_justice_area_legacy.sql")
    @DisplayName("Replace draft account validates payment-term enforcement against legacy results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void replaceValidatesPaymentTermsEnforcementAgainstSelectedResults() throws Exception {
        seedConflictingEnforcementResults();
        long id = 5L;
        String request = createRequestBody("Fine", "NEW", 1, "AAAA Trial Court")
            .replace("\"source\": \"MAC\",", "");
        String response = mockMvc.perform(put(URL_BASE + "/" + id)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", getIfMatchForDraftAccount(id))
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "NOENF")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.account.payment_terms.enforcements[0].result_id").value("NOENF"))
            .andReturn().getResponse().getContentAsString();
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        String savedAccount = getDraftAccount(id).getAccount();
        assertEquals("NOENF", objectMapper.readTree(savedAccount)
            .at("/payment_terms/enforcements/0/result_id").asText());
        mockMvc.perform(put(URL_BASE + "/" + id)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", getIfMatchForDraftAccount(id))
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "PRIS")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id PRIS is not an enforcement result")));
        assertEquals(objectMapper.readTree(savedAccount), objectMapper.readTree(getDraftAccount(id).getAccount()));
    }

    @Test
    @Transactional
    @Sql(scripts = "classpath:db/insertData/insert_into_local_justice_area_legacy.sql")
    @DisplayName("Create draft account validates payment-term enforcement against legacy results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void createValidatesPaymentTermsEnforcementAgainstSelectedResults() throws Exception {
        seedConflictingEnforcementResults();
        String request = createRequestBody("Fine", "NEW", 1, "AAAA Trial Court");
        final long count = draftAccountRepository.count();
        String response = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "NOENF")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.account.payment_terms.enforcements[0].result_id").value("NOENF"))
            .andReturn().getResponse().getContentAsString();
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        long id = objectMapper.readTree(response).get("draft_account_id").asLong();
        assertEquals("NOENF", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/payment_terms/enforcements/0/result_id").asText());
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(withPaymentTermsEnforcement(request, "PRIS")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id PRIS is not an enforcement result")));
        assertEquals(count + 1, draftAccountRepository.count());
    }

    @Test
    @Transactional
    @Sql(scripts = "classpath:db/insertData/insert_into_local_justice_area_legacy.sql")
    @DisplayName("Create draft account validates impositions against legacy results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void createValidatesImpositionsAgainstLegacyResults() throws Exception {
        seedConflictingImpositionResults();
        String request = createRequestBody("Fine", "NEW", 1, "AAAA Trial Court");
        final long count = draftAccountRepository.count();
        String response = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"LGIM\"")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.account.offences[0].impositions[0].result_id").value("LGIM"))
            .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(response).get("draft_account_id").asLong();
        assertEquals("LGIM", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/offences/0/impositions/0/result_id").asText());
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"OPIM\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id OPIM is not an imposition result")));
        assertEquals(count + 1, draftAccountRepository.count());
    }

    @Test
    @Transactional
    @Sql(scripts = "classpath:db/insertData/insert_into_local_justice_area_legacy.sql")
    @DisplayName("Replace draft account validates impositions against legacy results")
    @JiraStory("PO-11027")
    @JiraEpic("PO-5741")
    void replaceValidatesImpositionsAgainstLegacyResults() throws Exception {
        seedConflictingImpositionResults();
        long id = 5L;
        String request = createRequestBody("Fine", "NEW", 1, "AAAA Trial Court")
            .replace("\"source\": \"MAC\",", "");
        String response = mockMvc.perform(put(URL_BASE + "/" + id)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", getIfMatchForDraftAccount(id))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"LGIM\"")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.account.offences[0].impositions[0].result_id").value("LGIM"))
            .andReturn().getResponse().getContentAsString();
        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        assertEquals("LGIM", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/offences/0/impositions/0/result_id").asText());
        mockMvc.perform(put(URL_BASE + "/" + id)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", getIfMatchForDraftAccount(id))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request.replace("\"result_id\": \"FO\"", "\"result_id\": \"OPIM\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(containsString("result id OPIM is not an imposition result")));
        assertEquals("LGIM", objectMapper.readTree(getDraftAccount(id).getAccount())
            .at("/offences/0/impositions/0/result_id").asText());
    }

    @Test
    @DisplayName("Publish draft account does not return legacy server error in response [@PO-2819]")
    @JiraStory("PO-2819")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5945")
    void testPublishDraftAccountGobServerErrorIsNotReturnedInResponse() throws Exception {

        long draftAccountId = 3L;
        ResultActions actions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", getIfMatchForDraftAccount(draftAccountId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("73", "Publishing Pending", "A")));

        String body = actions.andReturn().getResponse().getContentAsString();
        log.info(":testPostDefendantAccountsSearch: Response body:\n{}", ToJsonString.toPrettyJson(body));

        actions.andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Result FCOST is not valid")))) // =server error msg
            .andExpect(content().string(containsString("An error was encountered during publication of the account")));
    }

    @Test
    @DisplayName("PO-10909: Create draft account - Should reject TFO fine originator from prosecutors in legacy mode")
    @JiraStory("PO-10909")
    @JiraEpic("PO-9031")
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

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_usesLegacyProsecutorForStringAndNumericOriginatorIds(boolean numericOriginatorId)
        throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", VALID_PROSECUTOR_ORIGINATOR_ID,
            LEGACY_PROSECUTOR_ORIGINATOR_NAME);
        if (numericOriginatorId) {
            request = request.replace("\"originator_id\": \"" + VALID_PROSECUTOR_ORIGINATOR_ID + "\"",
                "\"originator_id\": " + VALID_PROSECUTOR_ORIGINATOR_ID);
        }

        ResultActions create = mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());

        long draftAccountId = new JSONObject(create.andReturn().getResponse().getContentAsString())
            .getLong("draft_account_id");
        mockMvc.perform(get(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(numericOriginatorId
                ? jsonPath("$.account.originator_id").value(VALID_PROSECUTOR_ORIGINATOR_ID)
                : jsonPath("$.account.originator_id").value(Long.toString(VALID_PROSECUTOR_ORIGINATOR_ID)));
    }

    @Test
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_acceptsProsecutorFoundOnlyInLegacyTable() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", LEGACY_ONLY_PROSECUTOR_ORIGINATOR_ID,
            LEGACY_ONLY_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());
    }

    @Test
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_rejectsProsecutorFoundOnlyInOpalTable() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", OPAL_ONLY_PROSECUTOR_ORIGINATOR_ID,
            OPAL_ONLY_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError("$.originator_id: prosecutor id 9212 does not exist"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"));
    }

    @Test
    @JiraStory("PO-11043")
    @JiraEpic("PO-9031")
    void createDraftAccount_usesLegacyNameForProsecutorFoundInBothTables() throws Exception {
        String request = createRequestBody("Conditional Caution", "NEW", VALID_PROSECUTOR_ORIGINATOR_ID,
            VALID_PROSECUTOR_ORIGINATOR_NAME);

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError(
                    "$.originator_name: originator name 'Draft Account Validation Prosecutor' does not match "
                        + "prosecutor name 'Legacy Draft Account Validation Prosecutor' for id 9210"),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"));
    }

    @Autowired
    private OpalLocalJusticeAreaRepository opalLocalJusticeAreaRepository;

    @Autowired
    private LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;

    @Test
    @Transactional
    @Sql(scripts = "classpath:db/insertData/insert_into_local_justice_area_legacy.sql")
    @JiraStory("PO-10738")
    @JiraEpic("PO-9031")
    void createDraftAccount_validatesLjaNameAgainstLegacyTable() throws Exception {
        short id = 1;
        LocalJusticeAreaLegacyEntity legacyArea = localJusticeAreaLegacyRepository.findById(id).orElseThrow();
        legacyArea.setName("Legacy Split LJA");
        localJusticeAreaLegacyRepository.saveAndFlush(legacyArea);
        OpalLocalJusticeAreaEntity opalArea = opalLocalJusticeAreaRepository.findById(id).orElseGet(
            () -> OpalLocalJusticeAreaEntity.builder()
                .localJusticeAreaId(id)
                .addressLine1("Split Street")
                .ljaType(OpalLocalJusticeAreaType.LJA)
                .build());
        opalArea.setName("Opal Split LJA");
        opalLocalJusticeAreaRepository.saveAndFlush(opalArea);
        String request = createRequestBody("Fine", "TFO", id, "Opal Split LJA");

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(expectBadRequestWithoutStatus(
                expectedSingleReferenceValidationError(
                    "$.originator_name: originator name 'Opal Split LJA' does not match local justice area name "
                        + "'Legacy Split LJA' for id " + id),
                "https://hmcts.gov.uk/problems/invalid-reference-validation"));
    }

    private String createRequestBody(String accountType, String originatorType, long originatorId,
        String originatorName) {
        return createValidCreateRequestBody()
            .replace("\"account_type\": \"Fine\"", "\"account_type\": \"" + accountType + "\"")
            .replace("\"originator_type\": \"NEW\"", "\"originator_type\": \"" + originatorType + "\"")
            .replace("\"originator_name\": \"" + VALID_FINE_ORIGINATOR_NAME + "\"",
                "\"originator_name\": \"" + originatorName + "\"")
            .replace("\"originator_id\": \"" + VALID_FINE_ORIGINATOR_ID + "\"",
                "\"originator_id\": \"" + originatorId + "\"");
    }

    private static String createValidCreateRequestBody() {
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

    private static String expectedSingleReferenceValidationError(String detail) {
        return """
            Draft account reference validation failed with 1 error(s):
             - %s
            """.formatted(detail).stripIndent().stripTrailing();
    }

}
