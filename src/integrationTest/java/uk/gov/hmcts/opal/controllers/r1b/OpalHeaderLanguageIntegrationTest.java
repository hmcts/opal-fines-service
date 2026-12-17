package uk.gov.hmcts.opal.controllers.r1b;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.SEARCH_AND_VIEW_ACCOUNTS;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY;

import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.server.interfaces.LDClientInterface;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@TestPropertySource(properties = {
    "launchdarkly.enabled=true",
    "launchdarkly.sdk-key=header-test-key"
})
@Sql(scripts = "classpath:db/insertData/insert_into_welsh_header_accounts.sql",
    executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_welsh_header_accounts.sql",
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Opal header summaries derive Welsh-speaking values behind release-1b-1-1")
class OpalHeaderLanguageIntegrationTest extends AbstractIntegrationTest {

    private static final String FLAG_OVERRIDES = "welsh-header-flag-overrides";

    @MockitoBean
    private LDClientInterface ldClient;

    @Autowired
    private ConfigurableEnvironment environment;

    @BeforeEach
    void configureFlagsAndPermissions() {
        when(ldClient.boolVariation(anyString(), any(LDContext.class), anyBoolean()))
            .thenAnswer(invocation -> invocation.getArgument(2));
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions((short) 32601, SEARCH_AND_VIEW_ACCOUNTS);
        userStateStub.addPermissions((short) 32602, SEARCH_AND_VIEW_ACCOUNTS);
        userStateStub.addPermissions((short) 32603, SEARCH_AND_VIEW_ACCOUNTS);
    }

    @AfterEach
    void restoreFlagProperties() {
        environment.getPropertySources().remove(FLAG_OVERRIDES);
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({
        "true, 9260101, 32601, WLT, Y", "true, 9260102, 32602, WLF, N", "true, 9260103, 32603, WLN, N",
        "false, 9260101, 32601, WLT, N", "false, 9260102, 32602, WLF, N", "false, 9260103, 32603, WLN, N"
    })
    void defendantHeader_mapsStoredLanguage(boolean enabled, long accountId, short businessUnitId,
                                            String businessUnitCode, String expected) throws Exception {

        when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean())).thenReturn(enabled);

        assertDefendantHeader(accountId, businessUnitId, businessUnitCode, expected);
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({
        "MJ, true, 9260201, 32601, WLT, Y", "MJ, true, 9260202, 32602, WLF, N",
        "MJ, true, 9260203, 32603, WLN, N", "MJ, false, 9260201, 32601, WLT, N",
        "MJ, false, 9260202, 32602, WLF, N", "MJ, false, 9260203, 32603, WLN, N",
        "CF, true, 9260301, 32601, WLT, Y", "CF, true, 9260302, 32602, WLF, N",
        "CF, true, 9260303, 32603, WLN, N", "CF, false, 9260301, 32601, WLT, N",
        "CF, false, 9260302, 32602, WLF, N", "CF, false, 9260303, 32603, WLN, N"
    })
    void creditorHeader_mapsStoredLanguage(String type, boolean enabled, long accountId, short businessUnitId,
                                           String businessUnitCode, String expected) throws Exception {

        when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean())).thenReturn(enabled);

        assertCreditorHeader(type, accountId, businessUnitId, businessUnitCode, expected);
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({"true, Y", "false, N"})
    void headers_useConfiguredFallbackWhenFlagCannotBeEvaluated(boolean fallback, String expected) throws Exception {
        environment.getPropertySources().addFirst(new MapPropertySource(FLAG_OVERRIDES,
            Map.of(RELEASE_1B_1_1_ENABLED_PROPERTY, Boolean.toString(fallback))));

        assertDefendantHeader(9260101L, (short) 32601, "WLT", expected);
        assertCreditorHeader("MJ", 9260201L, (short) 32601, "WLT", expected);
        assertCreditorHeader("CF", 9260301L, (short) 32601, "WLT", expected);

        verify(ldClient, times(3)).boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), eq(fallback));
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({
        "true, defendant-accounts, 9260101", "false, defendant-accounts, 9260101",
        "true, major-creditor-accounts, 9260201", "false, major-creditor-accounts, 9260201"
    })
    void header_requiresPermissionInBothFlagStates(boolean enabled, String resource, long accountId) throws Exception {
        when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean())).thenReturn(enabled);
        userStateStub.setupWithNoPermissions();

        getHeader(resource, accountId)
            .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({
        "true, defendant-accounts", "false, defendant-accounts",
        "true, major-creditor-accounts", "false, major-creditor-accounts"
    })
    void header_notFoundInBothFlagStates(boolean enabled, String resource) throws Exception {
        when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean())).thenReturn(enabled);

        getHeader(resource, 999999999L)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @ParameterizedTest
    @JiraStory("PO-11607")
    @JiraEpic("PO-11478")
    @CsvSource({"defendant-accounts, 9260101", "major-creditor-accounts, 9260201"})
    void header_retainsEndpointReleaseControl(String resource, long accountId) throws Exception {
        when(ldClient.boolVariation(eq(RELEASE_1B), any(LDContext.class), anyBoolean())).thenReturn(false);
        when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean())).thenReturn(true);

        getHeader(resource, accountId)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.title").value("Feature Disabled"));
    }

    private void assertDefendantHeader(long accountId, short businessUnitId, String businessUnitCode,
                                       String expected) throws Exception {

        getHeader("defendant-accounts", accountId)
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string(HttpHeaders.ETAG, "\"7\""))
            .andExpect(jsonPath("$.defendant_account_id").value(Long.toString(accountId)))
            .andExpect(jsonPath("$.account_number").value("WDA" + (businessUnitId - 32600)))
            .andExpect(jsonPath("$.account_type").value("Fine"))
            .andExpect(jsonPath("$.collection_order").value(true))
            .andExpect(jsonPath("$.business_unit_summary.business_unit_id").value((int) businessUnitId))
            .andExpect(jsonPath("$.business_unit_summary.business_unit_code").value(businessUnitCode))
            .andExpect(jsonPath("$.business_unit_summary.welsh_speaking").value(expected))
            .andExpect(jsonPath("$.party_details.organisation_details.organisation_name")
                .value("Welsh header organisation"))
            .andExpect(jsonPath("$.payment_state_summary.imposed_amount").value(150.00))
            .andExpect(jsonPath("$.payment_state_summary.paid_amount").value(50.00))
            .andExpect(jsonPath("$.payment_state_summary.account_balance").value(100.00));
    }

    private void assertCreditorHeader(String type, long accountId, short businessUnitId, String businessUnitCode,
                                      String expected) throws Exception {

        getHeader("major-creditor-accounts", accountId)
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string(HttpHeaders.ETAG, "\"7\""))
            .andExpect(jsonPath("$.major_creditor.creditor_account_id").value(accountId))
            .andExpect(jsonPath("$.major_creditor.account_number").value("W" + type + (businessUnitId - 32600)))
            .andExpect(jsonPath("$.major_creditor.account_reference.creditor_account_type").value(type))
            .andExpect(jsonPath("$.major_creditor.name")
                .value("MJ".equals(type) ? "Welsh header creditor" : "Welsh header central fund"))
            .andExpect(jsonPath("$.business_unit_details.business_unit_id").value((int) businessUnitId))
            .andExpect(jsonPath("$.business_unit_details.business_unit_code").value(businessUnitCode))
            .andExpect(jsonPath("$.business_unit_details.welsh_speaking").value(expected))
            .andExpect(jsonPath("$.awaiting_payout").value(0));
    }

    private ResultActions getHeader(String resource, long accountId) throws Exception {
        return mockMvc.perform(get("/{resource}/{id}/header-summary", resource, accountId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .header(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken())
            .accept(MediaType.APPLICATION_JSON));
    }
}
