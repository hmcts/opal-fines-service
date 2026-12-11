package uk.gov.hmcts.opal.controllers.r1c;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "legacy"})
@TestPropertySource(properties = "launchdarkly.default-flag-values.is-legacy-mode=true")
@DisplayName("Tills Controller Legacy Mode Integration Test")
class TillsControllerLegacyModeIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {

    @Test
    @JiraStory("PO-3423")
    @JiraEpic("PO-2116")
    void rejectsAllocationInLegacyMode() throws Exception {
        mockMvc.perform(post("/tills/allocate").with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tills\":[{\"till_id\":1,\"business_unit_id\":78}]}"))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PO-2575 INT.08 - Rejects GET tills in legacy mode")
    @JiraStory("PO-2575")
    @JiraEpic("PO-2532")
    void getTills_rejectsLegacyMode() throws Exception {
        mockMvc.perform(get("/tills").with(userStateStub.getAuthenticaitonRequestPostProcessor()))
            .andExpect(status().isNotFound());
    }
}
