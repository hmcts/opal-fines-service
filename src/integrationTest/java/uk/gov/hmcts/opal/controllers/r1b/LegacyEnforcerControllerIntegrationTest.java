package uk.gov.hmcts.opal.controllers.r1b;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.clearInvocations;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.support.SpyInvocationSupport.countInvocationsByMethodName;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.dto.search.EnforcerSearchDto;
import uk.gov.hmcts.opal.repository.EnforcerRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration", "legacy"})
@TestPropertySource(properties = "opal.testing-support-endpoints.enabled=false")
@Slf4j(topic = "opal.LegacyEnforcerControllerIntegrationTest")
@Sql(scripts = {"classpath:db/insertData/insert_into_enforcers.sql",
    "classpath:db/insertData/insert_opal_enforcer_alignment.sql"}, executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = {"classpath:db/deleteData/delete_opal_enforcer_alignment.sql",
    "classpath:db/deleteData/delete_from_enforcers.sql"}, executionPhase = AFTER_TEST_CLASS)
@DisplayName("Legacy Enforcer Controller Integration Tests")
@Isolated
class LegacyEnforcerControllerIntegrationTest extends AbstractIntegrationTest {

    private static final String URL_BASE = "/enforcers";

    @MockitoSpyBean
    private EnforcerRepository enforcerRepository;

    @Test
    @JiraStory("PO-304")
    @JiraStory("PO-316")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-5891")
    void testGetEnforcerById() throws Exception {
        ResultActions actions = mockMvc.perform(get(URL_BASE + "/1"));

        String body = actions.andReturn().getResponse().getContentAsString();
        log.info(":testGetEnforcerById: Response body:\n{}", ToJsonString.toPrettyJson(body));

        actions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcerId").value(1L))
            .andExpect(jsonPath("$.enforcerCode").value(1))
            .andExpect(jsonPath("$.warrantReferenceSequence").value("101/09/00000"))
            .andExpect(jsonPath("$.warrantRegisterSequence").value(666))
            .andExpect(jsonPath("$.businessUnitId").value(10059))
            .andExpect(jsonPath("$.name").value("AAA Enforcers"))
            .andExpect(jsonPath("$.addressLine1").value("9 Enforcement Street"))
            .andExpect(jsonPath("$.addressLine2").value("Enformentville"))
            .andExpect(jsonPath("$.addressLine3").value("Enforcementon"))
            .andExpect(jsonPath("$.postcode").value("EF1 1EF"))
            .andExpect(jsonPath("$.nameCy").doesNotExist())
            .andExpect(jsonPath("$.addressLine1Cy").doesNotExist())
            .andExpect(jsonPath("$.addressLine2Cy").doesNotExist())
            .andExpect(jsonPath("$.addressLine3Cy").doesNotExist())
            .andExpect(jsonPath("$.addressLine4").doesNotExist());
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(body), "/enforcers/{enforcerId}");
    }

    @Test
    @JiraStory("PO-304")
    @JiraStory("PO-316")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-5889")
    void testGetEnforcerById_WhenEnforcerDoesNotExist() throws Exception {
        mockMvc.perform(get(URL_BASE + "/2"))
            .andExpect(status().isNotFound());
    }

    @Test
    @JiraStory("PO-304")
    @JiraStory("PO-316")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-5888")
    void testPostEnforcersSearch() throws Exception {
        ResultActions actions = mockMvc.perform(post(URL_BASE + "/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"aa\"}"));

        String body = actions.andReturn().getResponse().getContentAsString();
        log.info(":testPostEnforcersSearch: Response body:\n{}", ToJsonString.toPrettyJson(body));

        actions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$[0].enforcerId").value(1L))
            .andExpect(jsonPath("$[0].enforcerCode").value(1))
            .andExpect(jsonPath("$[0].warrantReferenceSequence").value("101/09/00000"))
            .andExpect(jsonPath("$[0].warrantRegisterSequence").value(666))
            .andExpect(jsonPath("$[0].businessUnitId").value(10059))
            .andExpect(jsonPath("$[0].name").value("AAA Enforcers"))
            .andExpect(jsonPath("$[0].addressLine1").value("9 Enforcement Street"))
            .andExpect(jsonPath("$[0].addressLine2").value("Enformentville"))
            .andExpect(jsonPath("$[0].addressLine3").value("Enforcementon"))
            .andExpect(jsonPath("$[0].postcode").value("EF1 1EF"))
            .andExpect(jsonPath("$[0].nameCy").doesNotExist())
            .andExpect(jsonPath("$[0].addressLine1Cy").doesNotExist())
            .andExpect(jsonPath("$[0].addressLine2Cy").doesNotExist())
            .andExpect(jsonPath("$[0].addressLine3Cy").doesNotExist());
        assertJsonResponseMatchesBundledSpec(objectMapper.readTree(body), "/enforcers/search", "POST", 200,
            "application/json");
    }

    @Test
    @JiraStory("PO-304")
    @JiraStory("PO-316")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-5890")
    void testPostEnforcersSearch_WhenEnforcerDoesNotExist() throws Exception {
        mockMvc.perform(post(URL_BASE + "/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(EnforcerSearchDto.builder()
                                .enforcerId("999999999")
                                .enforcerCode("001")
                                .warrantReferenceSequence("101/09/00000")
                                .warrantRegisterSequence("666")
                                .build().toJson()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @DisplayName("Get Enforcer Ref Data [@PO-304, @PO-316]")
    @JiraStory("PO-304")
    @JiraStory("PO-316")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-5887")
    void testGetEnforcerRefData() throws Exception {
        ResultActions actions = mockMvc.perform(get(URL_BASE).param("q", "AAA Enforcers"));

        String body = actions.andReturn().getResponse().getContentAsString();
        log.info(":testGetEnforcerRefData: Response body:\n{}", ToJsonString.toPrettyJson(body));

        actions.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.refData[?(@.enforcer_id == 1)].enforcer_code").value(hasItem(1)))
            .andExpect(jsonPath("$.refData[?(@.enforcer_id == 1)].name").value(hasItem("AAA Enforcers")));
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(body), "/enforcers");
    }

    @Test
    @DisplayName("Get Enforcer Ref Data uses cache on repeated identical request")
    @JiraStory("PO-7248")
    @JiraEpic("PO-8248")
    @JiraTestKey("PO-9394")
    void testGetEnforcerRefData_usesCacheOnRepeatedRequest() throws Exception {
        clearInvocations(enforcerRepository);

        String firstBody = performRequest();
        String secondBody = performRequest();

        assertEquals(firstBody, secondBody);
        assertEquals(1, countInvocationsByMethodName(enforcerRepository, "findAll"));
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Legacy search returns the legacy ID and business unit")
    void searchUsesLegacyIdAndBusinessUnit() throws Exception {
        mockMvc.perform(post(URL_BASE + "/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"alignment enforcer\",\"enforcerId\":\"8831001\"}"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].enforcerId").value(8831001))
            .andExpect(jsonPath("$[0].businessUnitId").value(31001));
    }

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Legacy detail uses the legacy ID and rejects the Opal code route")
    void detailRoutesUseLegacyId() throws Exception {
        mockMvc.perform(get("/v2/enforcers/31001")).andExpect(status().isNotFound());
        String body = mockMvc.perform(get(URL_BASE + "/8831001"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.enforcerId").value(8831001))
            .andExpect(jsonPath("$.enforcerCode").value(31001))
            .andExpect(jsonPath("$.businessUnitId").value(31001))
            .andExpect(jsonPath("$.name").value("Legacy alignment enforcer"))
            .andExpect(jsonPath("$.addressLine4").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(body), "/enforcers/{enforcerId}");
    }

    private String performRequest() throws Exception {
        return mockMvc.perform(get(URL_BASE))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    }

}
