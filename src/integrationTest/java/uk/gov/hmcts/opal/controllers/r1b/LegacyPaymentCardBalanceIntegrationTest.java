package uk.gov.hmcts.opal.controllers.r1b;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "legacy"})
@TestPropertySource(properties = {
    "launchdarkly.enabled=false",
    "RELEASE_1B_1_1_ENABLED=true"
})
@DisplayName("Legacy payment card balance validation")
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
class LegacyPaymentCardBalanceIntegrationTest extends AbstractLegacyDefendantsIntegrationTest {

    private static final String HEADER_SUMMARY = "getDefendantAccountHeaderSummary";
    private static final String ADD_PAYMENT_CARD_REQUEST = "addDefendantAccountPaymentCard";
    private static final String PAYMENT_CARD_SCENARIO = "payment card balance checked";
    private static final String BALANCE_CHECKED = "balance checked";
    private static final long ACCOUNT_ID = 901L;

    @Test
    @DisplayName("LEGACY: Negative balance is checked before submitting a payment card request")
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenBalanceIsNegative_checksBalanceAndSubmitsRequest() throws Exception {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY))
            .withRequestBody(matchingJsonPath("$[?(@.defendant_account_id == '901')]"))
            .inScenario(PAYMENT_CARD_SCENARIO)
            .whenScenarioStateIs(STARTED)
            .willSetStateTo(BALANCE_CHECKED)
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("<response><payment_state_summary><account_balance>-12.34</account_balance>"
                    + "</payment_state_summary></response>")));
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .inScenario(PAYMENT_CARD_SCENARIO)
            .whenScenarioStateIs(BALANCE_CHECKED)
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("""
            <response>
              <defendant_account_id>901</defendant_account_id>
              <version>4</version>
            </response>
            """)));

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_id").value(ACCOUNT_ID));

        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY)));
        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .withRequestBody(matchingJsonPath("$.defendant_account_id", equalTo("901")))
            .withRequestBody(matchingJsonPath("$.business_unit_id", equalTo("78")))
            .withRequestBody(matchingJsonPath("$.business_unit_user_id", equalTo("L078JG")))
            .withRequestBody(matchingJsonPath("$.version", equalTo("3"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "0.01"})
    @DisplayName("LEGACY: Zero or positive balance returns 422 without submitting a payment card request")
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenBalanceIsNotNegative_returns422WithoutSubmitting(String balance) throws Exception {
        stubHeaderSummary(200, balance);

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST)));
    }

    @Test
    @DisplayName("LEGACY: Header summary failure returns 5xx without submitting a payment card request")
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenHeaderSummaryFails_returns5xxWithoutSubmitting() throws Exception {
        stubHeaderSummary(500, "<error><message>Internal Server Error</message></error>");

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().is5xxServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST)));
    }

    @Test
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenHeaderSummaryHasNoBalance_returns5xxWithoutSubmitting() throws Exception {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY))
            .withRequestBody(matchingJsonPath("$[?(@.defendant_account_id == '901')]"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("<response><payment_state_summary></payment_state_summary></response>")));

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().is5xxServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.detail", containsString("Legacy account header summary has no account balance")));

        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST)));
    }

    @Test
    @DisplayName("LEGACY: Legacy version conflict is returned to the caller")
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenLegacyRejectsStaleVersion_returns409() throws Exception {
        stubHeaderSummary(200, "-12.34");
        stubPaymentCardRequest(409, "<error><message>Account version conflict</message></error>");

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.title").value("Conflict"));

        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY)));
        verify(1, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .withRequestBody(matchingJsonPath("$.version", equalTo("3"))));
    }

    @Test
    @JiraStory("PO-11614")
    @JiraEpic("PO-977")
    void addPaymentCardRequest_whenHeaderSummaryHasInvalidBalance_returns5xxWithoutSubmitting() throws Exception {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY))
            .withRequestBody(matchingJsonPath("$[?(@.defendant_account_id == '901')]"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody("<response><payment_state_summary><account_balance>invalid</account_balance>"
                    + "</payment_state_summary></response>")));

        mockMvc.perform(MockMvcRequestBuilders.post("/defendant-accounts/{id}/payment-card-request", ACCOUNT_ID)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
                .header("Business-Unit-Id", "78")
                .header(HttpHeaders.IF_MATCH, "3")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().is5xxServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.detail", containsString(
                "Legacy account header summary has an invalid account balance")));

        verify(0, postRequestedFor(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST)));
    }

    private void stubHeaderSummary(int responseStatus, String body) {
        String responseBody = responseStatus == 200
            ? "<response><payment_state_summary><account_balance>" + body
                + "</account_balance></payment_state_summary></response>"
            : body;
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(HEADER_SUMMARY))
            .withRequestBody(matchingJsonPath("$[?(@.defendant_account_id == '901')]"))
            .willReturn(aResponse()
                .withStatus(responseStatus)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody(responseBody)));
    }

    private void stubPaymentCardRequest(int responseStatus, String body) {
        stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo(ADD_PAYMENT_CARD_REQUEST))
            .willReturn(aResponse()
                .withStatus(responseStatus)
                .withHeader("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .withBody(body)));
    }
}
