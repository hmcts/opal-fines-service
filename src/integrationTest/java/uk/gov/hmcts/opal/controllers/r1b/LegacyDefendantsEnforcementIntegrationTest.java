package uk.gov.hmcts.opal.controllers.r1b;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonRequestMatchesBundledSpec;
import static uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountEnforcementService.REMOVE_ENFORCEMENT_HOLD;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.math.BigInteger;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;
import uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountEnforcementService;
import uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.LegacyDefendantsEnforcementIntegrationTest")
class LegacyDefendantsEnforcementIntegrationTest extends AbstractLegacyDefendantsIntegrationTest {

    @MockitoSpyBean
    private OpalEnforcerRepository opalEnforcerRepository;

    private static final String ENFORCEMENT_REQUEST = """
        {
          "result_id": "CONF",
          "enforcement_result_responses": [
            {
              "parameter_name": "amount_due",
              "response": "100.00"
            },
            {
              "parameter_name": "next_payment_date",
              "response": "2026-01-15"
            }
          ],
          "payment_terms": {
            "days_in_default": 30,
            "date_days_in_default_imposed": "2025-11-01",
            "extension": true,
            "reason_for_extension": "Financial hardship",
            "payment_terms_type": {
              "payment_terms_type_code": "B",
              "payment_terms_type_display_name": "By date"
            },
            "effective_date": "2025-11-15",
            "instalment_period": {
              "instalment_period_code": "M",
              "instalment_period_display_name": "Monthly"
            },
            "lump_sum_amount": 0.00,
            "instalment_amount": 150.00,
            "posted_details": {
              "posted_date": "2025-11-02T10:30:00",
              "posted_by": "System",
              "posted_by_name": "System User"
            }
          }
        }
        """;

    private static final String REMOVE_ENFORCEMENT_REQUEST = """
        {
          "reason": "remove hold reason"
        }
        """;

    private static final String BUSINESS_UNIT_ID = "78";
    private static final String IF_MATCH_VERSION = "1";

    private HttpHeaders enforcementHeaders(String bearerToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearerToken);
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, "1");
        return headers;
    }

    @Test
    @DisplayName("LEGACY: POST Add Enforcement - success")
    @JiraStory("PO-1918")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5928")
    void testPostAddEnforcement_Success() throws Exception {
        var res = mockMvc.perform(
            post("/defendant-accounts/72/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(enforcementHeaders(userStateStub.getBearerToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(ENFORCEMENT_REQUEST)
        );

        res.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcement_id").value("72"))
            .andExpect(jsonPath("$.defendant_account_id").value("72"))
            .andExpect(jsonPath("$.version").value(new BigInteger(OVER_LONG_VERSION)));
    }

    @Test
    @DisplayName("LEGACY: POST Add Enforcement - backend 500")
    @JiraStory("PO-1918")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5932")
    void testPostAddEnforcement_500Error() throws Exception {
        var res = mockMvc.perform(
            post("/defendant-accounts/500/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(enforcementHeaders(userStateStub.getBearerToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(ENFORCEMENT_REQUEST)
        );

        res.andExpect(status().is5xxServerError());
    }

    @Test
    @DisplayName("LEGACY: POST Add Enforcement - forbidden without ENTER_ENFORCEMENT")
    @JiraStory("PO-1918")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5930")
    void testPostAddEnforcement_403Forbidden() throws Exception {
        userStateStub.setupWithNoPermissions();

        ResultActions res = mockMvc.perform(
            post("/defendant-accounts/72/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(enforcementHeaders(userStateStub.getBearerToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(ENFORCEMENT_REQUEST)
        );

        String responseBody = res.andReturn().getResponse().getContentAsString();
        log.info(":legacyPostAddEnforcement_403Forbidden response:\n{}", ToJsonString.toPrettyJson(responseBody));

        res.andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/forbidden"))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.retriable").value(false));
    }

    @Test
    @DisplayName("LEGACY: POST Add Enforcement - unauthorized token rejected")
    @JiraStory("PO-1918")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5924")
    void testPostAddEnforcement_401Unauthorized() throws Exception {
        userStateStub.setupWithNoPermissions();

        mockMvc.perform(
                post("/defendant-accounts/72/enforcements")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(enforcementHeaders(userStateStub.getBearerToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("You do not have permission to access this resource"))
            .andExpect(jsonPath("$.retriable").value(false));
    }

    private HttpHeaders removeEnforcementHeaders(String bearerToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearerToken);
        headers.add("Business-Unit-Id", BUSINESS_UNIT_ID);
        headers.add(HttpHeaders.IF_MATCH, IF_MATCH_VERSION);
        return headers;
    }

    @Test
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - success")
    @JiraStory("PO-1919")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5926")
    void testPatchRemoveEnforcementHold_Success() throws Exception {
        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .patch("/defendant-accounts/72/remove-enf-hold")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(removeEnforcementHeaders(userStateStub.getBearerToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(REMOVE_ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));
    }

    @ParameterizedTest(name = "If-Match {0}")
    @CsvSource(value = {"1|1", "\"9223372036854775808\"|9223372036854775808"}, delimiter = '|')
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - sends the expected JSON request to legacy")
    @JiraStory("PO-11051")
    @JiraEpic("PO-1675")
    void testPatchRemoveEnforcementHold_RequestShape(String ifMatch, String expectedVersion) throws Exception {
        stubFor(WireMock.post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(REMOVE_ENFORCEMENT_HOLD))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_XML_VALUE)
                .withBody("""
                    <response>
                      <defendant_account_id>72</defendant_account_id>
                      <version>1</version>
                    </response>
                    """)));

        HttpHeaders headers = removeEnforcementHeaders(userStateStub.getBearerToken());
        headers.set(HttpHeaders.IF_MATCH, ifMatch);

        mockMvc.perform(MockMvcRequestBuilders.patch("/defendant-accounts/72/remove-enf-hold")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(REMOVE_ENFORCEMENT_REQUEST))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(REMOVE_ENFORCEMENT_HOLD))
            .withRequestBody(equalToJson("""
                {
                  "defendant_account_id": "72",
                  "business_unit_id": "78",
                  "business_unit_user_id": "L078JG",
                  "version": %s,
                  "reason": "remove hold reason"
                }
                """.formatted(expectedVersion), false, false)));
    }

    @Test
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - forbidden without ENTER_ENFORCEMENT")
    @JiraStory("PO-1919")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5925")
    void testPatchRemoveEnforcementHold_403Forbidden() throws Exception {
        userStateStub.setupWithNoPermissions();

        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .patch("/defendant-accounts/72/remove-enf-hold")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(removeEnforcementHeaders(userStateStub.getBearerToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(REMOVE_ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - unauthorized token rejected")
    @JiraStory("PO-1919")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5929")
    void testPatchRemoveEnforcementHold_401Unauthorized() throws Exception {
        userStateStub.setupWithNoPermissions();
        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .patch("/defendant-accounts/72/remove-enf-hold")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(removeEnforcementHeaders("bad_token"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(REMOVE_ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("You do not have permission to access this resource"))
            .andExpect(jsonPath("$.retriable").value(false));
    }

    @Test
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - missing If-Match rejected")
    @JiraStory("PO-1919")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5927")
    void testPatchRemoveEnforcementHold_missingIfMatch() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", BUSINESS_UNIT_ID);

        mockMvc.perform(
                MockMvcRequestBuilders
                    .patch("/defendant-accounts/72/remove-enf-hold")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(REMOVE_ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @DisplayName("LEGACY: PATCH Remove Enforcement Hold - invalid If-Match rejected")
    @JiraStory("PO-1919")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5931")
    void testPatchRemoveEnforcementHold_invalidIfMatch() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", BUSINESS_UNIT_ID);
        headers.add(HttpHeaders.IF_MATCH, "not-a-version");

        mockMvc.perform(
                MockMvcRequestBuilders
                    .patch("/defendant-accounts/72/remove-enf-hold")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(REMOVE_ENFORCEMENT_REQUEST)
            )
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @JiraEpic("PO-978")
    @JiraStory("PO-10829")
    @DisplayName("LEGACY: Next enforcement action data not included in response when in R1B mode")
    void testGetEnforcementStatus_hasNoLastEnforcementActionWhenR1bIsEnabled() throws Exception {
        ResultActions result = mockMvc.perform(get("/defendant-accounts/1234/enforcement-status")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("Authorization", userStateStub.getBearerToken()));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.last_enforcement_action.enforcement_action.result_id").value("MPSO"))
            .andExpect(jsonPath("$.next_enforcement_action_data").doesNotExist());
    }

    @Test
    @JiraEpic("PO-978")
    @JiraStory("PO-10829")
    @DisplayName("LEGACY: Get enforcement status has no last enforcement action")
    void testGetEnforcementStatus_hasNoLastEnforcementAction() throws Exception {
        ResultActions result = mockMvc.perform(get("/defendant-accounts/2009/enforcement-status")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("Authorization", userStateStub.getBearerToken()));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.last_enforcement_action").doesNotExist())
            .andExpect(jsonPath("$.next_enforcement_action_data").doesNotExist());
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Legacy override preserves the enforcer ID through the gateway")
    void patchEnforcerOverridePreservesLegacyIdThroughGateway() throws Exception {
        stubOverrideResponse("""
            <enforcer><enforcer_id>780000000021</enforcer_id><enforcer_name>Legacy enforcer</enforcer_name></enforcer>
            """);
        clearInvocations(opalEnforcerRepository);
        var result = patchOverride("""
            {"enforcement_override_result":{"enforcement_override_result_id":"FWEC"},
             "enforcer":{"enforcer_id":780000000021}}
            """);
        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_id").value(780000000021L))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_code").doesNotExist());
        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountService.PATCH_DEFENDANT_ACCOUNT))
            .withRequestBody(matchingJsonPath("$.defendant_account_id", equalTo("77")))
            .withRequestBody(matchingJsonPath("$.business_unit_id", equalTo("78")))
            .withRequestBody(matchingJsonPath("$.enforcement_override.enforcer.enforcer_id",
                equalTo("780000000021")))
            .withRequestBody(matchingJsonPath("$.enforcement_override.enforcer.enforcer_code", absent())));
        verifyNoInteractions(opalEnforcerRepository);
        assertJsonRequestMatchesBundledSpec(objectMapper.readTree(result.andReturn().getRequest().getContentAsString()),
            "/defendant-accounts/{id}", "PATCH", "application/json");
    }

    @ParameterizedTest
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @ValueSource(strings = {
        "{\"enforcement_override_result\":{\"enforcement_override_result_id\":\"FWEC\"},\"enforcer\":null}",
        "{\"enforcement_override_result\":{\"enforcement_override_result_id\":\"FWEC\"}}"
    })
    @DisplayName("Legacy override accepts a null or omitted enforcer")
    void patchOverrideAllowsNullOrOmittedEnforcer(String override) throws Exception {
        stubOverrideResponse("");
        clearInvocations(opalEnforcerRepository);
        patchOverride(override).andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_override.enforcer").doesNotExist());
        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountService.PATCH_DEFENDANT_ACCOUNT))
            .withRequestBody(matchingJsonPath("$.enforcement_override.enforcement_override_result"
                + ".enforcement_override_result_id", equalTo("FWEC")))
            .withRequestBody(matchingJsonPath("$.enforcement_override.enforcer", absent())));
        verifyNoInteractions(opalEnforcerRepository);
    }

    @ParameterizedTest
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @ValueSource(strings = {"{\"enforcer_code\":21}",
        "{\"enforcer_id\":780000000021,\"enforcer_code\":21}", "{}"})
    @DisplayName("Legacy override rejects invalid identifiers without calling the gateway")
    void patchRejectsInvalidEnforcerIdentifiersWithoutCallingGateway(String enforcer) throws Exception {
        clearInvocations(opalEnforcerRepository);
        patchOverride("{\"enforcer\":" + enforcer + "}")
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/invalid-reference-validation"));
        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountService.PATCH_DEFENDANT_ACCOUNT)));
        verifyNoInteractions(opalEnforcerRepository);
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Legacy enforcement creation forwards the enforcer ID unchanged")
    void addEnforcementPassesLegacyEnforcerIdToGatewayUnchanged() throws Exception {
        stubFor(WireMock.post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountEnforcementService.ADD_ENFORCEMENT))
            .willReturn(aResponse().withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("""
                    <response><defendant_account_id>77</defendant_account_id><version>2</version>
                      <enforcement_id>123</enforcement_id></response>
                    """)));
        clearInvocations(opalEnforcerRepository);
        var response = mockMvc.perform(post(URL_BASE + "/77/enforcements")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78").header(HttpHeaders.IF_MATCH, "1")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"result_id":"ABDC","enforcement_result_responses":[
                      {"parameter_name":"enforcer_id","response":"780000000021"}]}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_id").value("123"))
            .andReturn().getResponse().getContentAsString();
        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountEnforcementService.ADD_ENFORCEMENT))
            .withRequestBody(matchingJsonPath("$.enforcement_result_responses",
                equalToJson("""
                    [{"parameter_name":"enforcer_id","response":"780000000021"}]
                    """))));
        verifyNoInteractions(opalEnforcerRepository);
        assertJsonResponseMatchesBundledSpec(objectMapper.readTree(response),
            "/defendant-accounts/{defendantAccountId}/enforcements", "POST", 200, "application/json");
    }

    private ResultActions patchOverride(String override) throws Exception {
        return mockMvc.perform(patch(URL_BASE + "/77")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
            .header("Business-Unit-Id", "78").header(HttpHeaders.IF_MATCH, "1")
            .contentType(MediaType.APPLICATION_JSON).content("{\"enforcement_override\":" + override + "}"));
    }

    private void stubOverrideResponse(String enforcer) {
        stubFor(WireMock.post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountService.PATCH_DEFENDANT_ACCOUNT))
            .willReturn(aResponse().withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("""
                    <response><defendant_account_id>77</defendant_account_id><version>2</version>
                      <enforcement_override>
                        <enforcement_override_result>
                        <enforcement_override_result_id>FWEC</enforcement_override_result_id>
                          <enforcement_override_result_name>Override</enforcement_override_result_name>
                        </enforcement_override_result>
                        %s
                      </enforcement_override>
                    </response>
                    """.formatted(enforcer))));
    }

}
