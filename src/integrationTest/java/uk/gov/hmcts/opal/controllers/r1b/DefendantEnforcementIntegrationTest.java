package uk.gov.hmcts.opal.controllers.r1b;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.enforcement.EnforcementEntity;
import uk.gov.hmcts.opal.generated.model.AddEnforcementRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.EnforcementInstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPostedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementResultIdCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementResultResponseDefendantAccount;
import uk.gov.hmcts.opal.repository.EnforcementRepository;

abstract class DefendantEnforcementIntegrationTest extends AbstractIntegrationTest {
    @Autowired
    private EnforcementRepository enforcementRepository;

    protected static final String URL_BASE = "/defendant-accounts";
    protected static final Long BUSINESS_UNIT_ID = 77L;
    protected static final Long DEFENDANT_ACCOUNT_ID = 99000000000006L;
    protected static final Long COLLO_BUSINESS_UNIT_ID = 77L;
    protected static final Long COLLO_DEFENDANT_ACCOUNT_ID = 90007L;
    protected static final Long INVALID_DEFENDANT_ACCOUNT_ID = 404L;
    protected static final Long SCRIPTED_BUSINESS_UNIT_ID = 78L;
    protected static final Long SCRIPTED_DEFENDANT_ACCOUNT_ID = 77L;
    private static final Long HEARING_BUSINESS_UNIT_ID = 78L;
    private static final Long HEARING_DEFENDANT_ACCOUNT_ID = 78L;
    private static final String HEARING_COURT_CODE = "7";
    private static final Long HEARING_COURT_ID = 1L;
    private static final LocalDate HEARING_DATE = LocalDate.of(2026, 6, 1);

    protected static final List<EnforcementResultResponseDefendantAccount> fullResponses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason"),
        new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("14"),
        new EnforcementResultResponseDefendantAccount().parameterName("enforcer_id").response("50000000001"),
        new EnforcementResultResponseDefendantAccount().parameterName("earliest_release_date")
            .response("2026-05-01T00:00:00")
    );

    protected static final List<EnforcementResultResponseDefendantAccount> colloResponses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("a"),
        new EnforcementResultResponseDefendantAccount().parameterName("collectiontype").response("Wages"),
        new EnforcementResultResponseDefendantAccount().parameterName("reserveterms").response("aa")
    );

    protected static final List<EnforcementResultResponseDefendantAccount> minimumResponses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason")
    );

    protected static final List<EnforcementResultResponseDefendantAccount> nawtResponses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason"),
        new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response(HEARING_COURT_CODE),
        new EnforcementResultResponseDefendantAccount().parameterName("hearingdate").response(HEARING_DATE.toString())
    );

    protected static final List<EnforcementResultResponseDefendantAccount> release1b11Responses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("another test reason"),
        new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("7"),
        new EnforcementResultResponseDefendantAccount().parameterName("daysindefault").response("14"),
        new EnforcementResultResponseDefendantAccount().parameterName("enforcer").response("21"),
        new EnforcementResultResponseDefendantAccount().parameterName("earliestreleasedate")
            .response("2026-10-01T00:00:00"),
        new EnforcementResultResponseDefendantAccount().parameterName("courtcode").response(HEARING_COURT_CODE),
        new EnforcementResultResponseDefendantAccount().parameterName("hearingdate").response(HEARING_DATE.toString())
    );

    protected static final List<EnforcementResultResponseDefendantAccount> scriptedFullResponses = List.of(
        new EnforcementResultResponseDefendantAccount().parameterName("reason").response("test reason"),
        new EnforcementResultResponseDefendantAccount().parameterName("jail_days").response("14"),
        new EnforcementResultResponseDefendantAccount().parameterName("enforcer_id").response("780000000021"),
        new EnforcementResultResponseDefendantAccount().parameterName("earliest_release_date")
            .response("2026-05-01T00:00:00")
    );

    protected static final EnforcementPaymentTermsCommonStrict paymentTerms = new EnforcementPaymentTermsCommonStrict()
        .daysInDefault(7)
        .dateDaysInDefaultImposed(LocalDate.of(2026, 5, 28))
        .extension(true)
        .reasonForExtension("extension reason")
        .paymentTermsType(new EnforcementPaymentTermsTypeCommonStrict()
            .paymentTermsTypeCode(EnforcementPaymentTermsTypeCommonStrict.PaymentTermsTypeCodeEnum.B))
        .effectiveDate(LocalDate.of(2026, 10, 30))
        .instalmentPeriod(new EnforcementInstalmentPeriodCommonStrict()
            .instalmentPeriodCode(EnforcementInstalmentPeriodCommonStrict.InstalmentPeriodCodeEnum.W))
        .lumpSumAmount(BigDecimal.valueOf(500000L))
        .instalmentAmount(BigDecimal.valueOf(0.50))
        .postedDetails(new EnforcementPostedDetailsCommonStrict()
            .postedDate(LocalDate.of(2026, 5, 28).atStartOfDay())
            .postedBy("The Republic")
            .postedByName("Master Yoda"));


    void postEnforcementImpl_fullRequest_Success(Logger log) throws Exception {
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(fullResponses)
            .paymentTerms(paymentTerms)
            .build();

        String version = getCurrentDefendantAccountVersion(DEFENDANT_ACCOUNT_ID).toString();

        ResultActions resultActions = mockMvc.perform(
            post(URL_BASE + "/" + DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));

        String body = resultActions.andReturn().getResponse().getContentAsString();

        log.info(":testPostEnforcementImpl_fullRequest_Success: Response body: \n{}", ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("defendant_account_id").value("99000000000006"))
            .andExpect(jsonPath("version").exists())
            .andExpect(jsonPath("enforcement_id").exists());

        assertJsonResponseMatchesBundledSpec(objectMapper.readTree(body),
            "/defendant-accounts/{defendantAccountId}/enforcements", "POST", 200, "application/json");
    }

    void postEnforcementImpl_nawtWithHearingDetails_Success(Logger log) throws Exception {

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.NAWT)
            .enforcementResultResponses(nawtResponses)
            .paymentTerms(paymentTerms)
            .build();

        String version = getCurrentDefendantAccountVersion(HEARING_DEFENDANT_ACCOUNT_ID).toString();

        ResultActions resultActions = mockMvc.perform(
            post(URL_BASE + "/" + HEARING_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", HEARING_BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));

        String body = resultActions.andReturn().getResponse().getContentAsString();

        log.info(":testPostEnforcementImpl_fullRequest_Success: Response body: \n{}", ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("defendant_account_id").value(String.valueOf(HEARING_DEFENDANT_ACCOUNT_ID)))
            .andExpect(jsonPath("version").exists())
            .andExpect(jsonPath("enforcement_id").exists());

        EnforcementEntity enforcement = enforcementRepository.findById(
            objectMapper.readTree(body).get("enforcement_id").asLong()
        ).orElseThrow();
        assertEquals(HEARING_COURT_ID, enforcement.getHearingCourtId());
        assertEquals(HEARING_DATE.atStartOfDay(), enforcement.getHearingDate());

        JsonNode resultResponses = objectMapper.readTree(enforcement.getResultResponses());
        assertEquals(HEARING_COURT_CODE, resultResponses.get("courtcode").asText());
        assertEquals(HEARING_DATE.toString(), resultResponses.get("hearingdate").asText());
    }

    void postEnforcementImpl_release1b11WithNewResponseNames_persistsEnforcementDetails(Logger log)
        throws Exception {
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(release1b11Responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        String version = getCurrentDefendantAccountVersion(HEARING_DEFENDANT_ACCOUNT_ID).toString();

        ResultActions resultActions = mockMvc.perform(
            post(URL_BASE + "/" + HEARING_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", HEARING_BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":postEnforcementImpl_release1b11WithNewResponseNames_persistsEnforcementDetails: "
                + "response body: \n{}", ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("defendant_account_id").value(String.valueOf(HEARING_DEFENDANT_ACCOUNT_ID)))
            .andExpect(jsonPath("enforcement_id").exists());

        EnforcementEntity enforcement = enforcementRepository.findById(
            objectMapper.readTree(body).get("enforcement_id").asLong()
        ).orElseThrow();

        assertEquals(14, enforcement.getJailDays());
        assertEquals(780000000021L, enforcement.getEnforcerId());
        assertEquals(HEARING_COURT_ID, enforcement.getHearingCourtId());
        assertEquals(HEARING_DATE.atStartOfDay(), enforcement.getHearingDate());

        JsonNode resultResponses = objectMapper.readTree(enforcement.getResultResponses());
        assertEquals("another test reason", resultResponses.get("reason").asString());
        assertEquals("7", resultResponses.get("jail_days").asString());
        assertEquals("14", resultResponses.get("daysindefault").asString());
        assertEquals("21", resultResponses.get("enforcer").asString());
        assertEquals("2026-10-01T00:00:00", resultResponses.get("earliestreleasedate").asString());
        assertEquals(HEARING_COURT_CODE, resultResponses.get("courtcode").asString());
        assertEquals(HEARING_DATE.toString(), resultResponses.get("hearingdate").asString());
    }

    void postEnforcementImpl_release1b11WithPris_persistsEarliestReleaseDate(Logger log) throws Exception {
        LocalDateTime earliestReleaseDate = LocalDateTime.of(2026, 10, 1, 0, 0);
        List<EnforcementResultResponseDefendantAccount> responses = List.of(
            new EnforcementResultResponseDefendantAccount().parameterName("earliestreleasedate")
                .response(earliestReleaseDate.toString())
        );
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.PRIS)
            .enforcementResultResponses(responses)
            .paymentTerms((EnforcementPaymentTermsCommonStrict) null)
            .build();

        String version = getCurrentDefendantAccountVersion(HEARING_DEFENDANT_ACCOUNT_ID).toString();
        ResultActions resultActions = mockMvc.perform(
            post(URL_BASE + "/" + HEARING_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", HEARING_BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":postEnforcementImpl_release1b11WithPris_persistsEarliestReleaseDate: response body: \n{}",
            ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("defendant_account_id").value(String.valueOf(HEARING_DEFENDANT_ACCOUNT_ID)))
            .andExpect(jsonPath("enforcement_id").exists());

        EnforcementEntity enforcement = enforcementRepository.findById(
            objectMapper.readTree(body).get("enforcement_id").asLong()
        ).orElseThrow();

        assertEquals("PRIS", enforcement.getResultId());
        assertEquals(earliestReleaseDate, enforcement.getEarliestReleaseDate());

        JsonNode resultResponses = objectMapper.readTree(enforcement.getResultResponses());
        assertEquals(earliestReleaseDate.toString(), resultResponses.get("earliestreleasedate").asString());
    }

    void postEnforcementImpl_fullRequest_blockedByAccountControls(Logger log) throws Exception {
        final Integer versionBeforeRequest = getCurrentDefendantAccountVersion(SCRIPTED_DEFENDANT_ACCOUNT_ID);
        final Integer enforcementCountBeforeRequest =
            countEnforcementsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID);
        final Integer paymentTermCountBeforeRequest =
            countPaymentTermsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID);

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(scriptedFullResponses)
            .paymentTerms(paymentTerms)
            .build();

        ResultActions resultActions = postScriptedEnforcement(request);
        String body = resultActions.andReturn().getResponse().getContentAsString();

        log.info(":testPostEnforcementImpl_fullRequest_blockedByAccountControls: Response body: \n{}",
            ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("title").value("Unprocessable Content"))
            .andExpect(jsonPath("status").value(422))
            .andExpect(jsonPath("detail").value(
                "Defendant account update blocked: Zero balance check failed because account_balance is 99.42."
            ))
            .andExpect(jsonPath("retriable").value(false));

        assertEquals(versionBeforeRequest, getCurrentDefendantAccountVersion(SCRIPTED_DEFENDANT_ACCOUNT_ID));
        assertEquals(enforcementCountBeforeRequest,
            countEnforcementsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID));
        assertEquals(paymentTermCountBeforeRequest,
            countPaymentTermsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID));
    }

    void postEnforcementImpl_minimumRequest_blockedByAccountControls(Logger log) throws Exception {
        final Integer versionBeforeRequest = getCurrentDefendantAccountVersion(SCRIPTED_DEFENDANT_ACCOUNT_ID);
        final Integer enforcementCountBeforeRequest =
            countEnforcementsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID);
        final Integer paymentTermCountBeforeRequest =
            countPaymentTermsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID);

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(minimumResponses)
            .paymentTerms(paymentTerms)
            .build();

        ResultActions resultActions = postScriptedEnforcement(request);
        String body = resultActions.andReturn().getResponse().getContentAsString();

        log.info(":testPostEnforcementImpl_minimumRequest_blockedByAccountControls: Response body: \n{}",
            ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("title").value("Unprocessable Content"))
            .andExpect(jsonPath("status").value(422))
            .andExpect(jsonPath("detail").value(
                "Defendant account update blocked: Zero balance check failed because account_balance is 99.42."
            ))
            .andExpect(jsonPath("retriable").value(false));

        assertEquals(versionBeforeRequest, getCurrentDefendantAccountVersion(SCRIPTED_DEFENDANT_ACCOUNT_ID));
        assertEquals(enforcementCountBeforeRequest,
            countEnforcementsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID));
        assertEquals(paymentTermCountBeforeRequest,
            countPaymentTermsForDefendantAccount(SCRIPTED_DEFENDANT_ACCOUNT_ID));
    }

    void postEnforcementImpl_invalidDefendant_Failure(Logger log) throws Exception {
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(minimumResponses)
            .paymentTerms(paymentTerms)
            .build();

        String version = getCurrentDefendantAccountVersion(DEFENDANT_ACCOUNT_ID).toString();

        ResultActions resultActions = mockMvc.perform(
            post(URL_BASE + "/" + INVALID_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));

        String body = resultActions.andReturn().getResponse().getContentAsString();

        log.info(":testPostEnforcementImpl_fullRequest_Success: Response body: \n{}", ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().is4xxClientError())
            .andExpect(jsonPath("title").value("Entity Not Found"));
    }

    /**
     * Verifies that omitted payment terms pass request validation before the missing account returns 404.
     */
    void postEnforcementImpl_whenPaymentTermsIsOmitted_passesValidation() throws Exception {
        ObjectNode request = validEnforcementRequest();
        request.remove("payment_terms");

        postEnforcementToNonExistingAccountForFieldValidation(request)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    /**
     * Verifies that explicit null payment terms pass request validation before the missing account returns 404.
     */
    void postEnforcementImpl_whenPaymentTermsIsExplicitlyNull_passesValidation() throws Exception {
        ObjectNode request = validEnforcementRequest();
        request.putNull("payment_terms");

        postEnforcementToNonExistingAccountForFieldValidation(request)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    /**
     * Verifies that required nullable days in default must be included in payment terms.
     */
    void postEnforcementImpl_whenDaysInDefaultIsOmitted_returnsBadRequest() throws Exception {
        ObjectNode request = validEnforcementRequest();
        ((ObjectNode) request.get("payment_terms")).remove("days_in_default");

        postEnforcementToNonExistingAccountForFieldValidation(request)
            .andExpect(status().isBadRequest());
    }

    /**
     * Verifies that explicit null days in default pass request validation before the missing account returns 404.
     */
    void postEnforcementImpl_whenDaysInDefaultIsExplicitlyNull_passesValidation() throws Exception {
        ObjectNode request = validEnforcementRequest();
        ((ObjectNode) request.get("payment_terms")).putNull("days_in_default");

        postEnforcementToNonExistingAccountForFieldValidation(request)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    void postEnforcementImpl_colloWithPaymentTerms_preservesLastEnforcementAndReturnsResponses(Logger log)
        throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(
            (short) 77,
            PermissionV2.ENTER_ENFORCEMENT,
            PermissionV2.SEARCH_AND_VIEW_ACCOUNTS
        );

        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.COLLO)
            .enforcementResultResponses(colloResponses)
            .paymentTerms(paymentTerms)
            .build();

        String version = getCurrentDefendantAccountVersion(COLLO_DEFENDANT_ACCOUNT_ID).toString();

        ResultActions postResult = mockMvc.perform(
            post(URL_BASE + "/" + COLLO_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", COLLO_BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", version)
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON)
        );

        String postBody = postResult.andReturn().getResponse().getContentAsString();
        log.info(":postEnforcementImpl_colloWithPaymentTerms_preservesLastEnforcementAndReturnsResponses:"
                + " POST response body:\n{}",
            ToJsonString.toPrettyJson(postBody));

        postResult.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("defendant_account_id").value(String.valueOf(COLLO_DEFENDANT_ACCOUNT_ID)))
            .andExpect(jsonPath("enforcement_id").exists());

        ResultActions getResult = mockMvc.perform(
            get(URL_BASE + "/" + COLLO_DEFENDANT_ACCOUNT_ID + "/enforcement-status")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
        );

        String getBody = getResult.andReturn().getResponse().getContentAsString();
        log.info(":postEnforcementImpl_colloWithPaymentTerms_preservesLastEnforcementAndReturnsResponses:"
                + " GET response body:\n{}",
            ToJsonString.toPrettyJson(getBody));

        getResult.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcement_overview.collection_order.collection_order_flag").value(true))
            .andExpect(jsonPath("$.last_enforcement_action.enforcement_action.result_id").value("COLLO"))
            .andExpect(jsonPath("$.last_enforcement_action.reason").value("a"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[0].parameter_name").value("reason"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[0].response").value("a"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[1].parameter_name")
                .value("collectiontype"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[1].response").value("Wages"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[2].parameter_name")
                .value("reserveterms"))
            .andExpect(jsonPath("$.last_enforcement_action.result_responses[2].response").value("aa"));
    }

    private Integer getCurrentDefendantAccountVersion(Long defendantAccountId) {
        return defendantAccountVersionFor(defendantAccountId);
    }

    private Integer countEnforcementsForDefendantAccount(Long defendantAccountId) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM enforcements WHERE defendant_account_id = ?",
            Integer.class,
            defendantAccountId
        );
    }

    private Integer countPaymentTermsForDefendantAccount(Long defendantAccountId) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM payment_terms WHERE defendant_account_id = ?",
            Integer.class,
            defendantAccountId
        );
    }

    /**
     * Creates a complete valid request payload that tests can mutate to exercise validation rules.
     */
    private ObjectNode validEnforcementRequest() throws Exception {
        AddEnforcementRequestDefendantAccount request = AddEnforcementRequestDefendantAccount.builder()
            .resultId(EnforcementResultIdCommonStrict.ABDC)
            .enforcementResultResponses(minimumResponses)
            .paymentTerms(paymentTerms)
            .build();

        return (ObjectNode) objectMapper.readTree(objectMapper.writeValueAsString(request));
    }

    /**
     * Posts to a nonexistent account so a 404 confirms that the request passed validation.
     */
    private ResultActions postEnforcementToNonExistingAccountForFieldValidation(ObjectNode request) throws Exception {
        return mockMvc.perform(
            post(URL_BASE + "/" + INVALID_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", "0")
                .content(request.toString())
                .contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions postScriptedEnforcement(AddEnforcementRequestDefendantAccount request) throws Exception {
        return mockMvc.perform(
            post(URL_BASE + "/" + SCRIPTED_DEFENDANT_ACCOUNT_ID + "/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken())
                .header("Business-Unit-ID", SCRIPTED_BUSINESS_UNIT_ID.toString())
                .header("IF-MATCH", "0")
                .content(objectMapper.writeValueAsString(request))
                .contentType(MediaType.APPLICATION_JSON));
    }

}
