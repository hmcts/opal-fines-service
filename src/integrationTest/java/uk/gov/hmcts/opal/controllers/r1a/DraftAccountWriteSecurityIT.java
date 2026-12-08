package uk.gov.hmcts.opal.controllers.r1a;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.hmcts.opal.AbstractIntegrationWithSecurityTest;
import uk.gov.hmcts.opal.controllers.shared.util.DraftAccountTestData;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

/**
 * Verifies that rejected draft-account writes never reach the PDPO publisher.
 * The functional tests verify the HTTP responses against the deployed API.
 */
@TestPropertySource(properties = {
    "launchdarkly.default-flag-values.release-1a=true",
    "launchdarkly.default-flag-values.is-legacy-mode=false"
})
@DisplayName("Draft account write security and PDPO logging")
class DraftAccountWriteSecurityIT extends AbstractIntegrationWithSecurityTest {

    private static final String DRAFT_ACCOUNTS = "/draft-accounts";

    @MockitoBean
    private LoggingService loggingService;

    @Test
    @JiraStory("PO-2357")
    @JiraEpic("PO-2355")
    @DisplayName("PO-2357 - Invalid token rejects draft-account creation without publishing PDPO logs")
    void invalidTokenDoesNotPublishPdpoLogs() throws Exception {
        assertRejectedWithoutPdpoLogs("invalidToken");
    }

    @Test
    @JiraStory("PO-2357")
    @JiraEpic("PO-2355")
    @DisplayName("PO-2357 - Expired token rejects draft-account creation without publishing PDPO logs")
    void expiredTokenDoesNotPublishPdpoLogs() throws Exception {
        assertRejectedWithoutPdpoLogs(expiredToken);
    }

    @Test
    @JiraStory("PO-830")
    @JiraEpic("PO-2220")
    void replaceWithInvalidTokenDoesNotPublishPdpoLogs() throws Exception {
        assertRejectedWithoutPdpoLogs(put(DRAFT_ACCOUNTS + "/1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
            .header(HttpHeaders.IF_MATCH, "0")
            .content(DraftAccountTestData.Put.defaultData().toJson()));
    }

    @Test
    @JiraStory("PO-2358")
    @JiraEpic("PO-2355")
    void updateWithInvalidTokenDoesNotPublishPdpoLogs() throws Exception {
        assertRejectedWithoutPdpoLogs(patch(DRAFT_ACCOUNTS + "/1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer invalidToken")
            .content("{\"account_status\":\"Publishing Pending\"}"));
    }

    private void assertRejectedWithoutPdpoLogs(String token) throws Exception {
        assertRejectedWithoutPdpoLogs(post(DRAFT_ACCOUNTS)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .content(DraftAccountTestData.Post.defaultData().toJson()));
    }

    private void assertRejectedWithoutPdpoLogs(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(loggingService);
    }
}
