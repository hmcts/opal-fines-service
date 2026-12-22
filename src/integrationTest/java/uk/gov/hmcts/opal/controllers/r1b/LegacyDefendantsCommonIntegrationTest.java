package uk.gov.hmcts.opal.controllers.r1b;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;

import com.github.tomakehurst.wiremock.client.WireMock;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.LegacyDefendantsCommonIntegrationTest")
class LegacyDefendantsCommonIntegrationTest extends AbstractCommonDefendantsIntegrationTest {

    @Autowired
    private LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;

    @Test
    @Transactional
    @JiraStory("PO-10738")
    @JiraEpic("PO-9031")
    void enforcementStatus_readsLjaCodeFromLegacyTable() throws Exception {
        var legacyArea = localJusticeAreaLegacyRepository.findById((short) 240).orElseThrow();
        legacyArea.setLjaCode("T987");
        localJusticeAreaLegacyRepository.saveAndFlush(legacyArea);

        mockMvc.perform(get(URL_BASE + "/78/enforcement-status")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_override.lja.lja_id").value(240))
            .andExpect(jsonPath("$.enforcement_override.lja.lja_code").value("T987"));
    }

    @Test
    @JiraStory("PO-1907")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5917")
    void testGetHeaderSummaryInd() throws Exception {
        super.getHeaderSummary_Individual(log);
    }

    @Test
    @JiraStory("PO-1907")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5918")
    void testGetHeaderSummaryOrg() throws Exception {
        super.getHeaderSummary_Organisation(log);
    }

    @Test
    @JiraStory("PO-2086")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-5914")
    void testGetDefendantAccountsPaymentTerms_500Error() throws Exception {
        super.getDefendantAccountPaymentTerms_500Error(log);
    }

    @Test
    @JiraStory("PO-1909")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-5920")
    void testGetDefendantAccountsAtAGlance_500Error() throws Exception {
        super.getDefendantAccountAtAGlance_500Error(log);
    }

    @Test
    @JiraStory("PO-1696")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5921")
    void testGetEnforcementStatus() throws Exception {
        super.testGetEnforcementStatus(log, true);
    }

    @Test
    @JiraStory("PO-1696")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-5923")
    void testGetEnforcementStatus_forbidden_returns403() throws Exception {
        super.testGetEnforcementStatus_forbidden();
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Legacy at-a-glance preserves enforcement fields from gateway XML")
    void atAGlancePreservesLegacyEnforcerIdAndName() throws Exception {
        doNothing().when(loggingService).logAtAGlance(any(), any());
        stubFor(WireMock.post(urlPathEqualTo("/opal"))
            .atPriority(1)
            .withQueryParam("actionType", equalTo(LegacyDefendantAccountService.GET_DEFENDANT_AT_A_GLANCE))
            .willReturn(aResponse().withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("""
                    <response>
                      <version>1</version><defendant_account_id>77</defendant_account_id>
                      <account_number>TEST77</account_number><debtor_type>Defendant</debtor_type>
                      <is_youth>false</is_youth>
                      <party_details><party_id>1</party_id><organisation_flag>true</organisation_flag>
                        <organisation_details><organisation_name>Test organisation</organisation_name>
                        </organisation_details>
                      </party_details>
                      <address><address_line_1>Test address</address_line_1></address>
                      <payment_terms_summary>
                        <payment_terms_type><payment_terms_type_code>I</payment_terms_type_code></payment_terms_type>
                        <effective_date>2026-01-01</effective_date>
                        <instalment_period><instalment_period_code>M</instalment_period_code></instalment_period>
                        <lump_sum_amount>0.00</lump_sum_amount><instalment_amount>10.00</instalment_amount>
                      </payment_terms_summary>
                      <enforcement_status_summary>
                        <collection_order_made>true</collection_order_made>
                        <default_days_in_jail>0</default_days_in_jail>
                        <last_movement_date>2026-01-01</last_movement_date>
                        <last_enforcement_action><last_enforcement_action_id>FWEC</last_enforcement_action_id>
                          <last_enforcement_action_title>Override</last_enforcement_action_title>
                          </last_enforcement_action>
                        <enforcement_override>
                          <enforcement_override_result>
                            <enforcement_override_result_id>FWEC</enforcement_override_result_id>
                            <enforcement_override_result_name>Override</enforcement_override_result_name>
                          </enforcement_override_result>
                          <enforcer><enforcer_id>780000000021</enforcer_id>
                            <enforcer_name>Legacy national enforcer</enforcer_name></enforcer>
                          <lja><lja_id>240</lja_id><lja_name>Legacy LJA</lja_name></lja>
                        </enforcement_override>
                      </enforcement_status_summary>
                      <comments_and_notes><account_comment>Test comment</account_comment></comments_and_notes>
                    </response>
                    """)));
        String response = mockMvc.perform(get(URL_BASE + "/77/at-a-glance")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("Authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_id").value(780000000021L))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_name")
                .value("Legacy national enforcer"))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_code").doesNotExist())
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcement_override_result"
                + ".enforcement_override_result_id").value("FWEC"))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcement_override_result"
                + ".enforcement_override_result_title").value("Override"))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.lja.lja_id").value(240))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.lja.lja_name").value("Legacy LJA"))
            .andExpect(jsonPath("$.enforcement_status.last_enforcement_action.last_enforcement_action_id")
                .value("FWEC"))
            .andExpect(jsonPath("$.enforcement_status.last_enforcement_action.last_enforcement_action_title")
                .value("Override"))
            .andReturn().getResponse().getContentAsString();
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(response),
            "/defendant-accounts/{id}/at-a-glance");
    }

}
