package uk.gov.hmcts.opal.controllers.r1a;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.PUBLISHING_FAILURE_RESOLVED;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.SchemaPaths;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@Slf4j(topic = "opal.DraftAccountControllerPatchIntegrationTest")
@DisplayName("DraftAccountControllerPatchIntegrationTest")
class DraftAccountControllerPatchIntegrationTest extends CommonDraftAccountControllerIntegrationTest {

    @Test
    @DisplayName("Update draft account - Should return updated account details [@PO-973, @PO-745]")
    @JiraStory("PO-973")
    @JiraStory("PO-745")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5841")
    void testUpdateDraftAccount_success() throws Exception {
        Long draftAccountId = 8L; // not touched by any other PATCH/PUT test

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "A")));

        String response = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testUpdateDraftAccount_success: Response body:\n{}", ToJsonString.toPrettyJson(response));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
            .andExpect(jsonPath("$.business_unit_id").value(65))
            .andExpect(jsonPath("$.account_status").value("Published"))
            .andExpect(jsonPath("$.validated_by").value("L065JG"))
            .andExpect(jsonPath("$.validated_by_name").value("Pablo"))
            .andExpect(jsonPath("$.timeline_data").isArray());

        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
    }

    @Test
    @DisplayName("Update draft account - If-Match Conflict [@PO-2117]")
    @JiraStory("PO-2117")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5846")
    void testUpdateDraftAccount_conflict() throws Exception {
        Long draftAccountId = 6L;

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "\"9999999\"")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "A")));

        String response = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testUpdateDraftAccount_success: Response body:\n{}", ToJsonString.toPrettyJson(response));

        resultActions.andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.resourceType").value("uk.gov.hmcts.opal.entity.draft.DraftAccountEntity"))
            .andExpect(jsonPath("$.resourceId").value("6"))
            .andExpect(jsonPath("$.title").value("Conflict"));
    }

    @Tag("ExtendedTest")
    @Test
    @DisplayName("Update draft account - Should return 400 when timeline_data is supplied")
    @JiraStory("PO-747")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-7575")
    void testUpdateDraftAccount_timelineDataIsSupplied() throws Exception {
        String request = validUpdateRequestBody("65", "Publishing Pending", "A")
            .replace(
                "\"reason_text\": \"Reason A\"",
                "\"reason_text\": \"Reason A\",\n              \"timeline_data\": " + validTimelineDataJson().trim()
            );

        mockMvc.perform(patch(URL_BASE + "/" + 8)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"validated_by", "validated_by_name", "version"})
    @DisplayName("Update draft account - Should allow additional top-level fields during frontend compatibility period")
    @JiraStory("PO-2461")
    @JiraEpic("PO-2220")
    @JiraTestKey(value = "PO-11247", name = "[1] propertyName = \"validated_by\"")
    @JiraTestKey(value = "PO-11248", name = "[2] propertyName = \"validated_by_name\"")
    @JiraTestKey(value = "PO-11249", name = "[3] propertyName = \"version\"")
    void testUpdateDraftAccount_additionalTopLevelFieldIsSupplied(String propertyName) {
        String request = validUpdateRequestBody("65", "Publishing Pending", "A")
            .replace(
                "\"business_unit_id\": 65,",
                "\"business_unit_id\": 65,\n"
                    + "              \"%s\": \"client-value\",".formatted(propertyName)
            );

        assertDoesNotThrow(() ->
            jsonSchemaValidationService.validateOrError(request, SchemaPaths.UPDATE_DRAFT_ACCOUNT_REQUEST));
    }

    @Test
    @DisplayName("Patch draft account - user with CHECK_VALIDATE permission should succeed [@PO-1820]")
    @JiraStory("PO-1820")
    @JiraStory("PO-10196")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5849")
    void testPatchDraftAccount_withCheckValidatePermission_shouldSucceed() throws Exception {
        Long draftAccountId = 7L; // not touched by any other PATCH/PUT test
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "account_status": "Rejected",
                  "reason_text": "Reason for rejection",
                  "business_unit_id": 78
                }
                """));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPatchDraftAccount_withCheckValidatePermission_shouldSucceed: Response body:\n"
            + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("ETag", "\"1\""))
            .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
            .andExpect(jsonPath("$.account_status").value("Rejected"))
            .andExpect(jsonPath("$.account_status_date").value("2026-04-22T00:00:00Z"))
            .andExpect(jsonPath("$.timeline_data").isArray())
            .andExpect(jsonPath("$.timeline_data.length()").value(2))
            .andExpect(jsonPath("$.timeline_data[0].status").value("Created"))
            .andExpect(jsonPath("$.timeline_data[0].username").value("opal-test"))
            .andExpect(jsonPath("$.timeline_data[0].reason_text").doesNotExist())
            .andExpect(jsonPath("$.timeline_data[1].status").value("Rejected"))
            .andExpect(jsonPath("$.timeline_data[1].username").value("L078JG"))
            .andExpect(jsonPath("$.timeline_data[1].reason_text").value("Reason for rejection"));
    }

    @Test
    @DisplayName("Patch draft account - user with Publish Pending permission should succeed [@PO-991]")
    @JiraStory("PO-991")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5850")
    void testPatchDraftAccount_withPublishPending_shouldSucceed() throws Exception {
        Long draftAccountId = 9L; // not touched by any other PATCH/PUT test

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "D")));

        String response = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPatchDraftAccount_withPublishPending_shouldSucceed: PATCH Response body:\n{}",
            ToJsonString.toPrettyJson(response));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
            .andExpect(jsonPath("$.account_status").value("Published"))
            .andExpect(jsonPath("$.timeline_data").isArray());

        verify(securityEventLoggingService).logEvent(
            eq("Business Function - Approval of Draft Account"),
            eq("Success"),
            eq((short) 65),
            eq("Approval"),
            any(),
            any()
        );
    }

    @Test
    @DisplayName("Patch draft account - submitter cannot validate their own submission")
    @JiraStory("PO-2292")
    @JiraEpic("PO-2808")
    @JiraTestKey("PO-5847")
    void testPatchDraftAccount_submitterCannotValidate_returns403() throws Exception {
        Long draftAccountId = 7L; // submitted_by = user_003 in seed data
        userStateStub.getUserState().setUsername("normal@users.com");
        userStateStub.getUserState().getDomainBusinessUnitUsers(Domain.FINES)
            .getBusinessUnitUserForBusinessUnit((short) 78).get()
            .setBusinessUnitUserId("user_003");
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("78", "Publishing Pending", "A")));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/submitter-cannot-validate"))
            .andExpect(jsonPath("$.title").value("Submitter cannot validate"))
            .andExpect(jsonPath("$.detail")
                .value("A single user cannot submit and validate the same Draft Account"));

        verify(securityEventLoggingService).logEvent(
            eq("Business Function - Approval of Draft Account"),
            eq("Failure"),
            eq((short) 78),
            eq("Approval"),
            any(),
            any()
        );
    }

    @Test
    @DisplayName("Patch draft account - submitter cannot delete their own submission")
    @JiraStory("PO-2292")
    @JiraEpic("PO-2808")
    @JiraTestKey("PO-5848")
    void testPatchDraftAccount_submitterCannotDelete_returns403() throws Exception {
        Long draftAccountId = 7L; // submitted_by = user_003 in seed data
        userStateStub.getUserState().setUsername("user_003");
        userStateStub.getUserState().getDomainBusinessUnitUsers(Domain.FINES)
            .getBusinessUnitUserForBusinessUnit((short) 78).get()
            .setBusinessUnitUserId("user_003");
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("78", "Deleted", "A")));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/submitter-cannot-delete"))
            .andExpect(jsonPath("$.title").value("Submitter cannot delete"))
            .andExpect(jsonPath("$.detail")
                .value("A single user cannot submit and delete the same Draft Account"));

        verify(securityEventLoggingService, times(1)).logEvent(
            eq("Business Function - Deletion of Draft Account"),
            eq("Failure"),
            eq((short) 78),
            eq("Deletion"),
            any(LocalDateTime.class),
            eq(Map.of(
                "UserIdentifier", 500000000L,
                "DraftAccountIdentifier", draftAccountId,
                "DraftAccountSubmittedByUserIdentifier", "user_003"
            ))
        );
    }

    @Test
    @Sql(
        scripts = {
            "classpath:db/deleteData/delete_from_draft_accounts.sql",
            "classpath:db/insertData/insert_into_draft_accounts.sql"
        }
    )
    @Sql(
        scripts = {
            "classpath:db/deleteData/delete_from_draft_accounts.sql",
            "classpath:db/insertData/insert_into_draft_accounts.sql"
        },
        executionPhase = AFTER_TEST_METHOD
    )
    @DisplayName("Patch draft account - authorised different user can delete a submitted draft account")
    @JiraStory("PO-2461")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-11246")
    void testPatchDraftAccount_differentAuthorisedUserCanDelete_returns200() throws Exception {
        Long draftAccountId = 7L; // submitted_by = user_003 in seed data

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("78", "Deleted", "A")));

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
            .andExpect(jsonPath("$.account_status").value("Deleted"))
            .andExpect(jsonPath("$.validated_by").doesNotExist())
            .andExpect(jsonPath("$.validated_by_name").doesNotExist())
            .andExpect(jsonPath("$.timeline_data[1].status").value("Deleted"))
            .andExpect(jsonPath("$.timeline_data[1].username").value("L078JG"))
            .andExpect(jsonPath("$.timeline_data[1].reason_text").value("Reason A"));
    }


    @Test
    @DisplayName("Patch draft account - user with CREATE_MANAGE permission should be forbidden [@PO-1820]")
    @JiraStory("PO-1820")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5843")
    void testPatchDraftAccount_withCreateManagePermission_shouldFail403() throws Exception {
        Long draftAccountId = 6L;
        userStateStub.setupWithNoPermissions();
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("78", "Publishing Pending", "PO1820")));

        String body = resultActions.andReturn().getResponse().getContentAsString();
        log.info(":testPatchDraftAccount_withCreateManagePermission_shouldFail403: Response body:\n"
            + ToJsonString.toPrettyJson(body));

        resultActions.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Update draft account - user with no permission [@PO-973, @PO-831]")
    @JiraStory("PO-973")
    @JiraStory("PO-831")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5851")
    void testUpdateDraftAccount_trap403Response_noPermission() throws Exception {
        Long draftAccountId = 10L;
        String requestBody = "            {\n"
            + "                \"account_status\": \"Publishing Pending\",\n"
            + "                \"business_unit_id\": 5\n"
            + "            }";

        mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
            .andExpect(status().isForbidden());

    }

    @Test
    @JiraStory("PO-11857")
    @JiraEpic("PO-2355")
    void updateDraftAccountRollsBackWhenLoggingFails() throws Exception {
        // Arrange
        DraftAccountEntity seed = getDraftAccount(105L);
        DraftAccountEntity before = draftAccountRepository.saveAndFlush(DraftAccountEntity.builder()
            .businessUnit(seed.getBusinessUnit())
            .createdDate(seed.getCreatedDate())
            .submittedBy(seed.getSubmittedBy())
            .submittedByName(seed.getSubmittedByName())
            .account(seed.getAccount())
            .accountType(seed.getAccountType())
            .accountSnapshot(seed.getAccountSnapshot())
            .accountStatus(DraftAccountStatus.SUBMITTED)
            .accountStatusDate(seed.getCreatedDate())
            .timelineData("[]")
            .source(seed.getSource())
            .build());
        long draftAccountId = before.getDraftAccountId();
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        // Act
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", before.getVersion().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "X")));

        // Assert
        resultActions.andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
            .andExpect(jsonPath("$.account").doesNotExist());

        DraftAccountEntity after = getDraftAccount(draftAccountId);
        assertEquals(before.getAccountStatus(), after.getAccountStatus());
        assertEquals(before.getTimelineData(), after.getTimelineData());
        assertEquals(before.getVersion(), after.getVersion());
        assertEquals(before.getAccountId(), after.getAccountId());
    }

    @Test
    @DisplayName("Re-submit - Defendant only -> Re-submit Draft Account - Defendant PDPL")
    @JiraStory("PO-2358")
    @JiraEpic("PO-2355")
    @JiraTestKey("PO-5840")
    void testResubmitDraftAccount_pdpl_defendantOnly() throws Exception {
        final long draftIdAccount = 105L;

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftIdAccount)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .header("X-User-IP", "192.168.1.100")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "X")));

        String response = resultActions.andReturn().getResponse().getContentAsString();

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.draft_account_id").value(draftIdAccount));

        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);

        // For defendant-only we expect a single PDPL call (Re-submit Draft Account - Defendant)
        verify(loggingService, timeout(2000).times(1)).personalDataAccessLogAsync(captor.capture());

        List<PersonalDataProcessingLogDetails> logs = captor.getAllValues();

        assertEquals(1, logs.size());

        PersonalDataProcessingLogDetails log = logs.get(0);

        assertEquals("Re-submit Draft Account - Defendant", log.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.COLLECTION, log.getCategory());

        assertNotNull(log.getCreatedBy());
        assertEquals("500000000", log.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, log.getCreatedBy().getType());

        assertEquals("192.168.1.100", log.getIpAddress());

        assertNull(log.getRecipient());

        assertEquals(1, log.getIndividuals().size());
        assertEquals("105", log.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, log.getIndividuals().get(0).getType());

        assertNotNull(log.getCreatedAt());
    }

    @Test
    @DisplayName("Re-submit - pgToPay -> Parent or Guardian then Defendant PDPLs (order)")
    @JiraStory("PO-2358")
    @JiraEpic("PO-2355")
    @JiraTestKey("PO-5844")
    void testResubmitDraftAccount_pdpl_parentOrGuardianThenDefendant() throws Exception {
        final long draftIdAccount = 104L;

        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftIdAccount)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .header("X-User-IP", "192.168.1.100")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "Y")));

        String response = resultActions.andReturn().getResponse().getContentAsString();

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.draft_account_id").value(draftIdAccount));

        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);

        // Expect two calls: Parent or Guardian, then Defendant
        verify(loggingService, timeout(2000).times(2)).personalDataAccessLogAsync(captor.capture());
        List<PersonalDataProcessingLogDetails> logs = captor.getAllValues();

        assertEquals(2, logs.size());

        PersonalDataProcessingLogDetails l0 = logs.get(0);
        assertEquals("Re-submit Draft Account - Parent or Guardian", l0.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.COLLECTION, l0.getCategory());
        assertEquals("500000000", l0.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, l0.getCreatedBy().getType());
        assertEquals("192.168.1.100", l0.getIpAddress());
        assertNull(l0.getRecipient());
        assertEquals(1, l0.getIndividuals().size());
        assertEquals("104", l0.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, l0.getIndividuals().get(0).getType());
        assertNotNull(l0.getCreatedAt());

        PersonalDataProcessingLogDetails l1 = logs.get(1);
        assertEquals("Re-submit Draft Account - Defendant", l1.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.COLLECTION, l1.getCategory());
        assertEquals("500000000", l1.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, l1.getCreatedBy().getType());
        assertEquals("192.168.1.100", l1.getIpAddress());
        assertNull(l1.getRecipient());
        assertEquals(1, l1.getIndividuals().size());
        assertEquals("104", l1.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, l1.getIndividuals().get(0).getType());
        assertNotNull(l1.getCreatedAt());
    }

    @Test
    @DisplayName("Re-submit - adultOrYouthOnly WITH minor -> Defendant + Minor Creditor PDPLs (order)")
    @JiraStory("PO-2358")
    @JiraEpic("PO-2355")
    @JiraTestKey("PO-5845")
    void testResubmitDraftAccount_pdpl_defendantAndMinor() throws Exception {
        final long draftIdAccount = 8L; // previously used in your suite; confirm or replace if needed
        String ifMatch = getIfMatchForDraftAccount(draftIdAccount);
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftIdAccount)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", ifMatch)
            .header("X-User-IP", "192.168.1.100")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "A")));

        String response = resultActions.andReturn().getResponse().getContentAsString();

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.draft_account_id").value(draftIdAccount))
            .andExpect(jsonPath("$.business_unit_id").value(65));

        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);

        verify(loggingService, times(4)).personalDataAccessLogAsync(captor.capture());
        List<PersonalDataProcessingLogDetails> logs = captor.getAllValues();

        assertEquals(4, logs.size());

        PersonalDataProcessingLogDetails first = logs.get(0);
        assertEquals("Get Draft Account - Defendant", first.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, first.getCategory());
        assertEquals("500000000", first.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, first.getCreatedBy().getType());
        assertEquals("127.0.0.1", first.getIpAddress());
        assertEquals(1, first.getIndividuals().size());
        assertEquals("8", first.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, first.getIndividuals().get(0).getType());

        PersonalDataProcessingLogDetails second = logs.get(1);
        assertEquals("Get Draft Account - Minor Creditor", second.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, second.getCategory());
        assertEquals("500000000", second.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, second.getCreatedBy().getType());
        assertEquals("127.0.0.1", second.getIpAddress());
        assertEquals(1, second.getIndividuals().size());
        assertEquals("8", second.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, second.getIndividuals().get(0).getType());

        PersonalDataProcessingLogDetails third = logs.get(2);
        assertEquals("Re-submit Draft Account - Defendant", third.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.COLLECTION, third.getCategory());
        assertEquals("500000000", third.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, third.getCreatedBy().getType());
        assertEquals("192.168.1.100", third.getIpAddress());
        assertEquals(1, third.getIndividuals().size());
        assertEquals("8", third.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, third.getIndividuals().get(0).getType());

        PersonalDataProcessingLogDetails fourth = logs.get(3);
        assertEquals("Re-submit Draft Account - Minor Creditor", fourth.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.COLLECTION, fourth.getCategory());
        assertEquals("500000000", fourth.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, fourth.getCreatedBy().getType());
        assertEquals("192.168.1.100", fourth.getIpAddress());
        assertEquals(1, fourth.getIndividuals().size());
        assertEquals("8", fourth.getIndividuals().get(0).getIdentifier());
        assertEquals(PdplIdentifierType.DRAFT_ACCOUNT, fourth.getIndividuals().get(0).getType());

    }

    @Test
    @DisplayName("Update draft account (id=103) - company -> no PDPL logging occurs")
    @JiraStory("PO-2358")
    @JiraEpic("PO-2355")
    @JiraTestKey("PO-5842")
    void testUpdateDraftAccount_pdpl_id103_company_noPdpl() throws Exception {
        Long draftAccountId = 103L;
        ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken())
            .header("If-Match", "0")
            .header("X-User-IP", "192.168.1.100")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validUpdateRequestBody("65", "Publishing Pending", "B")));

        String response = resultActions.andReturn().getResponse().getContentAsString();

        resultActions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("ETag", "\"2\""))
            .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
            .andExpect(jsonPath("$.business_unit_id").value(65))
            .andExpect(jsonPath("$.account_status").value("Published"))
            .andExpect(jsonPath("$.timeline_data[1].username").value("L065JG"))
            .andExpect(jsonPath("$.timeline_data[1].status").value("Publishing Pending"))
            .andExpect(jsonPath("$.timeline_data[1].status_date").value(TIMELINE_STATUS_DATE.toString()))
            .andExpect(jsonPath("$.timeline_data[1].reason_text").value("Reason B"));

        jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);

        verify(loggingService, times(0)).personalDataAccessLogAsync(any());

    }

    @TestPropertySource(properties = {
        "launchdarkly.enabled=false",
        "launchdarkly.default-flag-values.release-1c-banking-interfaces=true"
    })
    @Nested
    class BankingInterfacesFeatureOn {

        @Test
        @DisplayName("Update draft account (id=11) - AC4 - PUBLISHING_FAILED -> PUBLISHING_FAILURE_RESOLVED allowed")
        @JiraStory("PO-10671")
        @JiraEpic("PO-7462")
        void testUpdateDraftAccount_canUpdateToPublishingFailureResolved() throws Exception {
            Long draftAccountId = 11L;

            ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBankingInterfacesUpdateRequestBody(PUBLISHING_FAILURE_RESOLVED, "A")));

            String response = resultActions.andReturn().getResponse().getContentAsString();

            resultActions.andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.draft_account_id").value(draftAccountId))
                .andExpect(jsonPath("$.business_unit_id").value(77))
                .andExpect(jsonPath("$.account_status").value("Publishing Failure Resolved"));

            jsonSchemaValidationService.validateOrError(response, GET_DRAFT_ACCOUNT_RESPONSE);
        }

        @Test
        @DisplayName("Update draft account (id=1) - AC4 - SUBMITTED -> PUBLISHING_FAILURE_RESOLVED not allowed")
        @JiraStory("PO-10671")
        @JiraEpic("PO-7462")
        void testUpdateDraftAccount_cannotUpdateToPublishingFailureResolved_ifCurrentStatusNotPublishingFailure()
            throws Exception {
            // current status is SUBMITTED so cannot update to PUBLISHING_FAILURE_RESOLVED
            Long draftAccountId = 1L;

            ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validUpdateRequestBody(77L, PUBLISHING_FAILURE_RESOLVED, "reason")));

            resultActions.andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }


    @TestPropertySource(properties = {
        "launchdarkly.enabled=false",
        "launchdarkly.default-flag-values.release-1c-banking-interfaces=false"
    })
    @Nested
    class BankingInterfacesFeatureOff {
        @Test
        @Sql(scripts = {"classpath:db/deleteData/delete_from_draft_accounts.sql",
            "classpath:db/insertData/insert_into_draft_accounts.sql"}
        )
        @Sql(scripts = {"classpath:db/deleteData/delete_from_draft_accounts.sql",
            "classpath:db/insertData/insert_into_draft_accounts.sql"},
            executionPhase = AFTER_TEST_METHOD
        )
        @DisplayName("Update draft account (id=11) - AC2 - ")
        @JiraStory("PO-10671")
        @JiraEpic("PO-7462")
        void testUpdateDraftAccount_cannotUpdateToPublishingFailureResolved() throws Exception {
            // current status is PUBLISHING_FAILED so if the feature was enabled this change would be valid
            Long draftAccountId = 11L;

            ResultActions resultActions = mockMvc.perform(patch(URL_BASE + "/" + draftAccountId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken())
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validUpdateRequestBody(77L, PUBLISHING_FAILURE_RESOLVED, "reason")));

            resultActions.andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        }
    }

}
