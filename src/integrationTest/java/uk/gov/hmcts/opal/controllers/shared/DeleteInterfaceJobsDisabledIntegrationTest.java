package uk.gov.hmcts.opal.controllers.shared;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@TestPropertySource(properties = {"opal.testing-support-endpoints.enabled=false"})
@DisplayName("Testing Support Interface Jobs Delete Disabled Controller Integration Tests")
@Tag("ExtendedTest")
public class DeleteInterfaceJobsDisabledIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {
    private static final String URL = "/testing-support/interface-jobs";

    @Test
    @JiraStory("PO-2578")
    @JiraEpic("PO-2468")
    @DisplayName("PO-2578 - Testing support disabled, DELETE /testing-support/interface-jobs returns 404")
    void shouldReturn404() throws Exception {
        mockMvc.perform(delete(URL)
            .queryParam("ids", "987651")
            .accept(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(status().isNotFound());
    }
}
