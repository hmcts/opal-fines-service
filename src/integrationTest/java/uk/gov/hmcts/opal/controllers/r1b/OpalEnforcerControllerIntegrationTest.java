package uk.gov.hmcts.opal.controllers.r1b;

import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@DisplayName("Opal Enforcer Controller Integration Tests")
@TestPropertySource(properties = "opal.testing-support-endpoints.enabled=false")
@Sql(scripts = "classpath:db/insertData/insert_opal_enforcer_alignment.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_opal_enforcer_alignment.sql", executionPhase = AFTER_TEST_CLASS)
@Isolated
class OpalEnforcerControllerIntegrationTest extends AbstractIntegrationTest {

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal detail uses the code and maps English and Welsh addresses")
    void detailUsesOpalCodeAndMapsAllAddressLines() throws Exception {
        var response = mockMvc.perform(get("/v2/enforcers/31001"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcerCode").value(31001))
            .andExpect(jsonPath("$.name").value("Alpha alignment enforcer"))
            .andExpect(jsonPath("$.nameCy").value("Gorfodwr cyntaf"))
            .andExpect(jsonPath("$.enforcerId").doesNotExist())
            .andExpect(jsonPath("$.businessUnitId").doesNotExist())
            .andExpect(jsonPath("$.addressLine4").value("Test address four"))
            .andExpect(jsonPath("$.addressLine5").value("Test address five"))
            .andExpect(jsonPath("$.addressLine4Cy").value("Cyfeiriad pedwar"))
            .andExpect(jsonPath("$.addressLine5Cy").value("Cyfeiriad pump"))
            .andExpect(jsonPath("$.warrantRegisterSequence").value(123))
            .andReturn().getResponse().getContentAsString();
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(response), "/v2/enforcers/{enforcerCode}");
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal detail supports an enforcer without a legacy row or address")
    void detailWorksWithoutAnyLegacyRowAndWithNullAddress() throws Exception {
        mockMvc.perform(get("/v2/enforcers/31002"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcerCode").value(31002))
            .andExpect(jsonPath("$.addressLine1").doesNotExist());
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal detail rejects the legacy route and unknown codes")
    void detailReturns404ForLegacyRouteAndUnknownCode() throws Exception {
        mockMvc.perform(get("/enforcers/8831001")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v2/enforcers/32767")).andExpect(status().isNotFound());
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal reference data filters Welsh names and handles no matches")
    void referenceDataFiltersWelshNamesAndReturnsEmptyResults() throws Exception {
        mockMvc.perform(get("/enforcers").param("q", "GORFODWR"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.refData[0].enforcer_code").value(31001));
        mockMvc.perform(get("/enforcers").param("q", "nonexistent-alignment-enforcer"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal search supports code, address and sequence criteria")
    void searchUsesCodeAddressAndSequenceCriteria() throws Exception {
        var response = mockMvc.perform(post("/enforcers/search").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"enforcerCode":"31001","name":"alpha","nameCy":"cyntaf",
                     "addressLine":"address three","addressLineCy":"tri","postcode":"GIR",
                     "warrantReferenceSequence":"ALIGN/001","warrantRegisterSequence":"123"}
                    """))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].enforcerCode").value(31001))
            .andExpect(jsonPath("$[0].enforcerId").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        assertJsonResponseMatchesBundledSpec(objectMapper.readTree(response), "/enforcers/search", "POST", 200,
            "application/json");
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Opal search filters inherited Welsh address fields")
    void searchFiltersInheritedAddressFields() throws Exception {
        mockMvc.perform(post("/enforcers/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"alignment enforcer\"}"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].enforcerCode").value(31001))
            .andExpect(jsonPath("$[1].enforcerCode").value(31002));
        mockMvc.perform(post("/enforcers/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"alignment enforcer\",\"addressLineCy\":\"tri\"}"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(post("/enforcers/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"alignment enforcer\",\"addressLineCy\":\"absent\"}"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$").isEmpty());
    }

    @ParameterizedTest
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @ValueSource(strings = {"{\"enforcerId\":\"8831001\"}", "{\"enforcerCode\":\"32768\"}",
        "{\"enforcerCode\":\"bad\"}", "{\"warrantRegisterSequence\":\"2147483648\"}"})
    @DisplayName("Opal search rejects legacy IDs and invalid numeric criteria")
    void searchRejectsLegacyIdsAndInvalidNumericCriteria(String criteria) throws Exception {
        mockMvc.perform(post("/enforcers/search").contentType(MediaType.APPLICATION_JSON).content(criteria))
            .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @ValueSource(strings = {"not-a-code", "32768", "-32769"})
    @DisplayName("Opal detail rejects malformed and out-of-range codes")
    void detailRejectsInvalidCodes(String code) throws Exception {
        mockMvc.perform(get("/v2/enforcers/" + code)).andExpect(status().isBadRequest());
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Runtime OpenAPI documents both enforcer detail routes")
    void runtimeOpenApiExposesBothDetailRoutes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.paths['/v2/enforcers/{enforcerCode}'].get.operationId").value("getEnforcerByCode"))
            .andExpect(jsonPath("$.paths['/enforcers/{enforcerId}'].get.operationId").value("getEnforcerById"));
    }

}
