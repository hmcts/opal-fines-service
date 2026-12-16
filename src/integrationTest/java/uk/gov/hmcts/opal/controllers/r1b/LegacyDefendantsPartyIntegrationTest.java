package uk.gov.hmcts.opal.controllers.r1b;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.LegacyDefendantsPartyIntegrationTest")
class LegacyDefendantsPartyIntegrationTest extends AbstractLegacyDefendantsIntegrationTest {

    private static final String ALIASES_PATH =
        "$.defendant_account_party.party_details.organisation_details.organisation_aliases";

    @MockitoBean
    private LoggingService loggingService;

    private static final String PUT_PARTY_REQUEST = """
        {
                "defendant_account_party_type": "Defendant",
                "is_debtor": false,
                "party_details": {
                "party_id": "20010",
                "organisation_flag": true,
                "organisation_details": { "organisation_name": "StillCo" }
             },
             "address": {
                 "address_line_1": "",
                 "address_line_2": null,
                 "address_line_3": null,
                 "address_line_4": null,
                 "address_line_5": null,
                 "postcode": null
             },
             "contact_details": null,
             "vehicle_details": null,
             "employer_details": null,
             "language_preferences": null
        }
        """;

    @BeforeEach
    void setupLoggingService() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    private HttpHeaders partyHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, "\"1\"");
        return headers;
    }

    @Test
    @DisplayName("LEGACY: Get Defendant Account Party - Happy Path [@PO-1973]")
    @JiraStory("PO-1973")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-5935")
    void testGetDefendantAccountParty_Happy() throws Exception {

        ResultActions actions = mockMvc.perform(
            get(URL_BASE + "/77/defendant-account-parties/77")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()));

        String body = actions.andReturn().getResponse().getContentAsString();
        String etag = actions.andReturn().getResponse().getHeader("ETag");

        log.info(":legacy_getDefendantAccountParty_Happy body:\n{}", ToJsonString.toPrettyJson(body));
        log.info(":legacy_getDefendantAccountParty_Happy ETag: {}", etag);

        actions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"))
            .andExpect(jsonPath("$.defendant_account_party.is_debtor").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.party_id").value("77"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.individual_details.surname")
                .value("Alex Graham"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.individual_details.forenames").doesNotExist())
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[0].alias_id")
                .value("777"))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[0].forenames")
                .value("welsh test account"))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[0].sequence_number")
                .value(1))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[0].surname")
                .value("HAS WELSH CHARACTERS"))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[1].alias_id")
                .value("778"))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[1].forenames")
                .value("Alias 2 fn"))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[1].sequence_number")
                .value(2))
            .andExpect(jsonPath(
                "$.defendant_account_party.party_details.individual_details.individual_aliases[1].surname")
                .value("ALIAS 2 LN"))
            .andExpect(jsonPath("$.defendant_account_party.address.address_line_1").value("Lumber House"))
            .andExpect(header().string("ETag", matchesPattern("\"\\d+\"")));

    }

    @Test
    @DisplayName("LEGACY: Get Defendant Account Party - Organisation Only [@PO-1973]")
    @JiraStory("PO-1973")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-5937")
    void testGetDefendantAccountParty_Organisation() throws Exception {

        ResultActions actions = mockMvc.perform(
            get(URL_BASE + "/555/defendant-account-parties/555")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()));

        String body = actions.andReturn().getResponse().getContentAsString();
        String etag = actions.andReturn().getResponse().getHeader("ETag");

        log.info(":legacy_getDefendantAccountParty_Organisation body:\n{}", ToJsonString.toPrettyJson(body));
        log.info(":legacy_getDefendantAccountParty_Organisation ETag: {}", etag);

        actions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_flag").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_details.organisation_name")
                .value("TechCorp Solutions Ltd"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.individual_details").doesNotExist())
            .andExpect(header().string("ETag", OVER_LONG_VERSION_ETAG));

    }

    @Test
    @JiraEpic("PO-11478")
    @JiraStory("PO-11477")
    @DisplayName("LEGACY: Get Defendant Account Party - Organisation Aliases")
    void testGetDefendantAccountParty_OrganisationAliases() throws Exception {
        ResultActions result = mockMvc.perform(get(URL_BASE + "/555/defendant-account-parties/555")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.party_details.party_id").value("555"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_flag").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_details.organisation_name")
                .value("TechCorp Solutions Ltd"))
            .andExpect(jsonPath(ALIASES_PATH).isArray())
            .andExpect(jsonPath(ALIASES_PATH + ".length()").value(2))
            .andExpect(jsonPath(ALIASES_PATH + "[0].alias_id").value("40010"))
            .andExpect(jsonPath(ALIASES_PATH + "[0].sequence_number").value(1))
            .andExpect(jsonPath(ALIASES_PATH + "[0].organisation_name").value("TechCorp Trading"))
            .andExpect(jsonPath(ALIASES_PATH + "[1].alias_id").value("40011"))
            .andExpect(jsonPath(ALIASES_PATH + "[1].sequence_number").value(2))
            .andExpect(jsonPath(ALIASES_PATH + "[1].organisation_name").value("TechCorp Services"));
    }

    @Test
    @JiraEpic("PO-11478")
    @JiraStory("PO-11477")
    @DisplayName("LEGACY: Get Defendant Account Party - Organisation Aliases Absent")
    void testGetDefendantAccountParty_OrganisationAliasesAbsent() throws Exception {
        ResultActions result = mockMvc.perform(get(URL_BASE + "/556/defendant-account-parties/556")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken()));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.party_details.party_id").value("556"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_flag").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_details.organisation_name")
                .value("TechCorp Solutions Ltd"))
            .andExpect(jsonPath(ALIASES_PATH).hasJsonPath())
            .andExpect(jsonPath(ALIASES_PATH).value(nullValue()));
    }

    @Test
    @JiraEpic("PO-11478")
    @JiraStory("PO-11477")
    @DisplayName("LEGACY: Get Defendant Account Party - Organisation Aliases Empty")
    void testGetDefendantAccountParty_OrganisationAliasesEmpty() throws Exception {
        ResultActions result = mockMvc.perform(get(URL_BASE + "/557/defendant-account-parties/557")
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header("authorization", userStateStub.getBearerToken()));

        result.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.party_details.party_id").value("557"))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_flag").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_details.organisation_name")
                .value("TechCorp Solutions Ltd"))
            .andExpect(jsonPath(ALIASES_PATH).isArray())
            .andExpect(jsonPath(ALIASES_PATH + ".length()").value(0));
    }

    @Test
    @DisplayName("LEGACY: Get Defendant Account Party - 500 Error [@PO-1973]")
    @JiraStory("PO-1973")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-5934")
    void testGetDefendantAccountParty_500Error() throws Exception {
        ResultActions actions = mockMvc.perform(
            get(URL_BASE + "/500/defendant-account-parties/500")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()));

        String body = actions.andReturn().getResponse().getContentAsString();
        log.info(":legacy_getDefendantAccountParty_500Error body:\n{}", ToJsonString.toPrettyJson(body));

        actions.andExpect(status().is5xxServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
            .andExpect(header().doesNotExist("ETag"));
    }

    @Test
    @DisplayName("LEGACY: PUT Replace DAP")
    @JiraStory("PO-1974")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-5933")
    void testPutReplaceDefAccParty_Success() throws Exception {
        var res = mockMvc.perform(
            put("/defendant-accounts/77/defendant-account-parties/77")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(partyHeaders())
                .contentType(MediaType.APPLICATION_JSON)
                .content(PUT_PARTY_REQUEST)
        );

        log.info("PUT DAP missing DAP resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isOk())
            .andExpect(header().string("etag", matchesPattern("\"\\d+\"")))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type")
                .value("Defendant"));
    }

    @Test
    @DisplayName("LEGACY: PUT Replace DAP")
    @JiraStory("PO-1974")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-5936")
    void testPutReplaceDefAccParty_500Error() throws Exception {
        var res = mockMvc.perform(
            put("/defendant-accounts/500/defendant-account-parties/500")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).headers(partyHeaders())
                .contentType(MediaType.APPLICATION_JSON)
                .content(PUT_PARTY_REQUEST)
        );

        log.info("PUT DAP missing DAP resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().is5xxServerError());
    }
}
