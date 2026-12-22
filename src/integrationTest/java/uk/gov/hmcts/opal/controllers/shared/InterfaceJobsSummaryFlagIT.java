package uk.gov.hmcts.opal.controllers.shared;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration"})
@TestPropertySource(properties = {
    "launchdarkly.default-flag-values.release-1c-payment=false"
})
@DisplayName("Interface Jobs Summary Flag Integration Tests")
@Tag("ExtendedTest")
class InterfaceJobsSummaryFlagIT extends AbstractIntegrationTest implements Release1CEnabled {

    private static final String URL = "/interface-jobs/summary";

    @Test
    @DisplayName("PO-2574 INT.11 - Handles disabled feature")
    @JiraStory("PO-2574")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-9395")
    void handlesDisabledFeature() throws Exception {
        mockMvc.perform(get(URL)
                .queryParam("business_unit_ids", "2574"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Feature Disabled"));
    }
}
