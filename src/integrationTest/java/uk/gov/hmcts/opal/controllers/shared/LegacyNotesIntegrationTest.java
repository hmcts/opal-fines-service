package uk.gov.hmcts.opal.controllers.shared;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okXml;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.client.WireMock;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.LegacyDefendantsIntegrationTest01")
public class LegacyNotesIntegrationTest extends NotesIntegrationTest {

    @MockitoBean
    private LoggingService loggingService;

    @Test
    @JiraStory("PO-1566")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5958")
    void testPostAddNotesSuccess() throws Exception {
        super.legacyTestAddNoteSuccess(log);
    }

    @Test
    @JiraStory("PO-1566")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5957")
    void testSearchDefendantAccount_NoAccountsFound() throws Exception {
        super.legacyTestAddNote500Error(log);
    }

    @ParameterizedTest(name = "Legacy addNote error {0} returns HTTP {2}")
    @CsvSource({
        "-20013, Account not found, 404, entity-not-found",
        "-20015, Account state has changed, 409, optimistic-locking"
    })
    @JiraStory("PO-11304")
    @JiraEpic("PO-11917")
    void mapsLegacyDefendantNoteErrors(String code, String message, int expectedStatus, String problemType)
        throws Exception {
        stubFor(WireMock.post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo("addNote"))
            .willReturn(okXml("""
                <response>
                  <error_response>
                    <error_code>%s</error_code>
                    <error_message>%s</error_message>
                  </error_response>
                </response>
                """.formatted(code, message))));

        AddNoteRequestNotes request = AddNoteRequestNotes.builder()
            .activityNote(NoteCommon.builder()
                .recordId("780000000001")
                .recordType(NoteCommon.RecordTypeEnum.DEFENDANT_ACCOUNTS)
                .noteType(NoteCommon.NoteTypeEnum.AA)
                .noteText("Synthetic activity note")
                .build())
            .build();

        mockMvc.perform(post(URL_BASE)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header(HttpHeaders.IF_MATCH, OVER_LONG_VERSION_ETAG)
                .header("Business-Unit-Id", 78)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().is(expectedStatus))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/" + problemType));

        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo("addNote"))
            .withRequestBody(matchingJsonPath("$.version", equalTo(OVER_LONG_VERSION))));
    }

    @Test
    @JiraStory("PO-10341")
    @JiraEpic("PO-812")
    void testPostAddNoteForLegacyOnlyAccount() throws Exception {
        super.legacyOnlyAccountAddNoteSuccess(log);
    }

    @Test
    @JiraStory("PO-10341")
    @JiraEpic("PO-812")
    void testPostAddNoteThenFetchHeaderSummaryForLegacyOnlyAccount() throws Exception {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
        super.legacyOnlyAccountAddNoteThenFetchHeaderSummary(log);
    }

    @Test
    @JiraStory("PO-10341")
    @JiraEpic("PO-812")
    void testPostAddNoteThenFetchHistoryForLegacyOnlyAccount() throws Exception {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        super.legacyOnlyAccountAddNoteThenFetchHistory(log);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nonNotesPermissions")
    @JiraStory("PO-1566")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5959")
    @JiraTestKey(value = "PO-9418", name = "CREATE_MANAGE_DRAFT_ACCOUNTS")
    @JiraTestKey(value = "PO-9419", name = "ACCOUNT_ENQUIRY_NOTES")
    @JiraTestKey(value = "PO-9420", name = "ACCOUNT_ENQUIRY")
    @JiraTestKey(value = "PO-9421", name = "COLLECTION_ORDER")
    @JiraTestKey(value = "PO-9422", name = "CHECK_VALIDATE_DRAFT_ACCOUNTS")
    @JiraTestKey(value = "PO-9423", name = "SEARCH_AND_VIEW_ACCOUNTS")
    @JiraTestKey(value = "PO-9424", name = "ACCOUNT_MAINTENANCE")
    @JiraTestKey(value = "PO-9425", name = "AMEND_PAYMENT_TERMS")
    @JiraTestKey(value = "PO-9426", name = "ENTER_ENFORCEMENT")
    @JiraTestKey(value = "PO-9427", name = "VIEW_CREDITOR_BACS")
    @JiraTestKey(value = "PO-9428", name = "CONSOLIDATE")
    @JiraTestKey(value = "PO-9429", name = "ADD_AND_REMOVE_PAYMENT_HOLD")
    @JiraTestKey(value = "PO-9430", name = "PROCESS_AND_ALLOCATE_PAYMENTS")
    @JiraTestKey(value = "PO-9431", name = "AUTO_ENFORCEMENT")
    @Tag("ExtendedTest")
    void testLegacyNotes_Forbidden(FinesPermission permission) throws Exception {
        super.postNotes_UserWithoutPermission(permission);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("businessUnitAuthorizationScenarios")
    @JiraStory("PO-1566")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5960")
    @JiraTestKey(value = "PO-9432", name = "missing Business-Unit-Id header")
    @JiraTestKey(value = "PO-9433", name = "wrong business unit in header")
    @JiraTestKey(value = "PO-9434", name = "permission present in another BU")
    void testLegacyNotes_BusinessUnitAuthorization(BusinessUnitAuthorizationScenario scenario)
        throws Exception {
        super.postNotes_BusinessUnitAuthorization(scenario);
    }

}
