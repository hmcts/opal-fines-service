package uk.gov.hmcts.opal.controllers.r1b;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.LegacyDefendantsUtil.getPaymentTermsRequestSampleAsJson;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@TestPropertySource(properties = {
    "launchdarkly.enabled=false"
})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.LegacyDefendantsPaymentsIntegrationTest")
class LegacyDefendantsPaymentsIntegrationTest extends AbstractLegacyDefendantsIntegrationTest
    implements Release1BEnabled {

    private static final String ADD_PAYMENT_CARD_REQUEST = "addDefendantAccountPaymentCard";

    @Test
    @DisplayName("LEGACY: Add Payment Card Request – Happy Path [@PO-2088]")
    @JiraStory("PO-2088")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-5941")
    void testAddPaymentCardRequest_Happy() throws Exception {
        stubAddPaymentCardResponse(200, """
            <response>
              <defendant_account_id>901</defendant_account_id>
              <version>4</version>
            </response>
            """, "\"business_unit_user_id\":\"L078JG\"");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add("If-Match", "3");

        ResultActions result = mockMvc.perform(
            MockMvcRequestBuilders.post("/defendant-accounts/901/payment-card-request")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
        );

        String body = result.andReturn().getResponse().getContentAsString();
        log.info(":legacyAddPaymentCardRequest_Happy body:\n{}", ToJsonString.toPrettyJson(body));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value(901));

        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo("getDefendantAccountHeaderSummary")));
    }

    @Test
    @DisplayName("LEGACY: Add Payment Card Request – 500 Error [@PO-2088]")
    @JiraStory("PO-2088")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-5938")
    void testAddPaymentCardRequest_500() throws Exception {
        stubAddPaymentCardResponse(500, "<error><message>Internal Server Error</message></error>");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add("If-Match", "1");

        ResultActions result = mockMvc.perform(
            MockMvcRequestBuilders.post("/defendant-accounts/555/payment-card-request")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
        );

        log.info(":legacyAddPaymentCardRequest_500 body:\n{}", result.andReturn().getResponse().getContentAsString());

        result.andExpect(status().is5xxServerError());
    }

    @Test
    @DisplayName("LEGACY: POST Add Payment Terms - Success")
    @JiraStory("PO-2087")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-5939")
    void addPaymentTerms_whenGatewayResponseWithSuccess_thenReturnMappedResponse() throws Exception {
        userStateStub.addPermissions((short) 69, FinesPermission.values());
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "69");
        headers.add(HttpHeaders.IF_MATCH, "\"1\"");
        var response = mockMvc.perform(
            MockMvcRequestBuilders.post("/defendant-accounts/69/payment-terms")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(getPaymentTermsRequestSampleAsJson())
        );

        response.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.payment_terms").exists())
            .andExpect(jsonPath("$.payment_terms.days_in_default").value(14))
            .andExpect(jsonPath("$.payment_card_last_requested").value("2026-02-20"))
            .andExpect(jsonPath("$.last_enforcement").value("NOTICE_SENT"));
    }

    @Test
    @DisplayName("LEGACY: POST Add Payment Terms - Handle 500 error from the gateway")
    @JiraStory("PO-2087")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-5940")
    void addPaymentTerms_whenGatewayResponseWithException_thenDoNotReturnEntity() throws Exception {
        userStateStub.addPermissions((short) 500, FinesPermission.values());
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "500");
        headers.add(HttpHeaders.IF_MATCH, "\"1\"");

        var response = mockMvc.perform(
            MockMvcRequestBuilders.post("/defendant-accounts/500/payment-terms")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(getPaymentTermsRequestSampleAsJson())
        );

        response.andExpect(status().is5xxServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
            .andExpect(jsonPath("$.payment_terms").doesNotExist())
            .andExpect(jsonPath("$.payment_terms.days_in_default").doesNotExist())
            .andExpect(jsonPath("$.payment_card_last_requested").doesNotExist())
            .andExpect(jsonPath("$.last_enforcement").doesNotExist());
    }

    @Test
    @DisplayName("LEGACY: GET latest payment terms maps instalment details")
    @JiraStory("PO-11119")
    @JiraEpic("PO-979")
    void getPaymentTermsLatest_mapsInstalmentDetails() throws Exception {
        userStateStub.addPermissions((short) 69, FinesPermission.values());
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo("getDefendantAccountPaymentTerms"))
            .withRequestBody(matchingJsonPath("$[?(@.defendant_account_id == '69')]"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBodyFile("legacy/DefendantAccount/getPaymentTerms_instalments_v2.xml")));

        var response = mockMvc.perform(
            MockMvcRequestBuilders.get("/defendant-accounts/69/payment-terms/latest")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
        );

        response.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.payment_terms.reason_for_extension").value("Updated instalments"))
            .andExpect(jsonPath("$.payment_terms.effective_date").value("2026-01-15"))
            .andExpect(jsonPath("$.payment_terms.payment_terms_type.payment_terms_type_code").value("I"))
            .andExpect(jsonPath("$.payment_terms.instalment_period.instalment_period_code").value("M"))
            .andExpect(jsonPath("$.payment_terms.instalment_period.instalment_period_display_name")
                .value("Monthly"))
            .andExpect(jsonPath("$.payment_terms.instalment_amount").value(45.00))
            .andExpect(jsonPath("$.payment_card_last_requested").value("2026-01-15"))
            .andExpect(jsonPath("$.last_enforcement").value(nullValue()));
    }

    private void stubAddPaymentCardResponse(int status, String body) {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .willReturn(aResponse()
                .withStatus(status)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody(body)));
    }

    private void stubAddPaymentCardResponse(int status, String body, String expectedRequestBody) {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .withRequestBody(containing(expectedRequestBody))
            .willReturn(aResponse()
                .withStatus(status)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody(body)));
    }
}
