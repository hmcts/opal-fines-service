package uk.gov.hmcts.opal.controllers.shared;

import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@DisplayName("Opal mode reference data source integration tests")
@Sql(scripts = "classpath:db/insertData/insert_opal_only_reference_data.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_opal_only_reference_data.sql", executionPhase = AFTER_TEST_CLASS)
@Isolated
class OpalReferenceDataSourceIntegrationTest extends ReferenceDataSourceIntegrationTest {

    @Override
    @Test
    @DisplayName("Enforcer reference data includes rows held only in the Opal table")
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    void enforcerReferenceDataExcludesOpalOnlyRows() throws Exception {
        mockMvc.perform(get("/enforcers").param("q", "OPAL_ONLY"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.refData[0].enforcer_code").exists())
            .andExpect(jsonPath("$.refData[0].enforcer_id").doesNotExist());
    }

    @Override
    @Test
    @DisplayName("Prosecutor reference data includes rows held only in the Opal table")
    @JiraStory("PO-10741")
    @JiraEpic("PO-9031")
    void prosecutorReferenceDataExcludesOpalOnlyRows() throws Exception {
        mockMvc.perform(get("/prosecutors")
                .param("q", "OPAL_ONLY")
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.ref_data").isNotEmpty());
    }

    @Test
    @DisplayName("Local justice area reference data includes rows held only in the Opal table")
    @JiraStory("PO-11209")
    @JiraEpic("PO-9031")
    @JiraStory("PO-10738")
    void localJusticeAreaReferenceDataExcludesOpalOnlyRows() throws Exception {
        mockMvc.perform(get("/local-justice-areas")
                .param("q", "OPAL_ONLY")
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.refData").isNotEmpty());
    }

    @Test
    @DisplayName("Result reference data includes rows held only in the Opal table")
    @JiraStory("PO-11209")
    @JiraEpic("PO-9031")
    void resultReferenceDataExcludesOpalOnlyRows() throws Exception {
        mockMvc.perform(get("/results")
                .param("result_ids", "OPONLY")
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.refData").isNotEmpty());
    }

}
