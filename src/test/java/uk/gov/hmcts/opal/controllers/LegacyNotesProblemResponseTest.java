package uk.gov.hmcts.opal.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.ADD_ACCOUNT_ACTIVITY_NOTES;

import java.math.BigInteger;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.legacy.client.LegacyGatewayClient;
import uk.gov.hmcts.opal.common.legacy.config.LegacyGatewayProperties;
import uk.gov.hmcts.opal.common.legacy.service.LegacyGatewayService;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.controllers.advice.GlobalExceptionHandler;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyAddNoteRequest;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.service.NotesService;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.legacy.LegacyNotesService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.OpalNotesService;
import uk.gov.hmcts.opal.service.proxy.NotesProxy;

class LegacyNotesProblemResponseTest {

    private static final short BUSINESS_UNIT_ID = 77;

    private MockMvc mockMvc;
    private LegacyGatewayClient gatewayClient;

    @BeforeEach
    void setUp() {
        gatewayClient = mock(LegacyGatewayClient.class);
        LegacyGatewayProperties properties = new LegacyGatewayProperties();
        properties.setUrl("http://example.invalid/opal");
        LegacyNotesService legacyNotesService = new LegacyNotesService(new LegacyGatewayService(properties,
            gatewayClient));
        DynamicConfigService config = mock(DynamicConfigService.class);
        when(config.isLegacyMode()).thenReturn(true);

        BusinessUnitUser businessUnitUser = BusinessUnitUser.builder()
            .businessUnitId(BUSINESS_UNIT_ID)
            .businessUnitUserId("TESTUSER")
            .permissions(Set.of(ADD_ACCOUNT_ACTIVITY_NOTES.toCommonPermission()))
            .build();
        UserStateService userStateService = mock(UserStateService.class);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserState.builder()
            .userId(1L).userName("test-user").businessUnitUser(Set.of(businessUnitUser)).build());

        NotesProxy proxy = new NotesProxy(mock(OpalNotesService.class), legacyNotesService, config);
        NotesService notesService = new NotesService(proxy, userStateService);
        mockMvc = standaloneSetup(new NotesApiController(notesService, mock(FeatureToggleApi.class)))
            .setControllerAdvice(new GlobalExceptionHandler(), new OpalGlobalExceptionHandler())
            .build();
    }

    @ParameterizedTest(name = "{0} returns {1} {2}")
    @CsvSource({"defendant_accounts, 404, entity-not-found", "creditor_accounts, 400, illegal-argument"})
    void mapsLegacyAccountNotFound(String recordType, int expectedStatus, String expectedType) throws Exception {
        stubLegacyError("-20013", "Account not found");

        postNote(recordType, "9223372036854775807", "\"1\"")
            .andExpect(status().is(expectedStatus))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/" + expectedType))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.detail").isNotEmpty())
            .andExpect(jsonPath("$.retriable").value(false));
    }

    @Test
    void mapsLegacyVersionConflictForDefendantAccount() throws Exception {
        String accountId = "770000000077";
        BigInteger staleVersion = new BigInteger("9223372036854775808");
        stubLegacyError("-20015", "Account state has changed");

        postNote("defendant_accounts", accountId, "\"" + staleVersion + "\"")
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/optimistic-locking"))
            .andExpect(jsonPath("$.title").value("Conflict"))
            .andExpect(jsonPath("$.detail").value("Account state has changed"))
            .andExpect(jsonPath("$.retriable").value(false))
            .andExpect(jsonPath("$.resourceType").value(DefendantAccountEntity.class.getName()))
            .andExpect(jsonPath("$.resourceId").value(accountId));

        ArgumentCaptor<LegacyAddNoteRequest> request = ArgumentCaptor.forClass(LegacyAddNoteRequest.class);
        verify(gatewayClient).post(eq("addNote"), anyString(), request.capture());
        assertEquals(staleVersion, request.getValue().getVersion());
        verifyNoMoreInteractions(gatewayClient);
    }

    private void stubLegacyError(String code, String message) {
        when(gatewayClient.post(eq("addNote"), anyString(), any(LegacyAddNoteRequest.class)))
            .thenReturn(ResponseEntity.ok("""
                <response>
                  <error_response>
                    <error_code>%s</error_code>
                    <error_message>%s</error_message>
                  </error_response>
                </response>
                """.formatted(code, message)));
    }

    private ResultActions postNote(String recordType, String recordId, String ifMatch) throws Exception {
        return mockMvc.perform(post("/notes")
                .header("Business-Unit-Id", BUSINESS_UNIT_ID)
                .header(HttpHeaders.IF_MATCH, ifMatch)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "activity_note": {
                        "record_id": "%s",
                        "record_type": "%s",
                        "note_type": "AA",
                        "note_text": "Test note"
                      }
                    }
                    """.formatted(recordId, recordType)));
    }
}
