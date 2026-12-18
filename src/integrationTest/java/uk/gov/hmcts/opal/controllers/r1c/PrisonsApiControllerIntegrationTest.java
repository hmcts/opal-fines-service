package uk.gov.hmcts.opal.controllers.r1c;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.PrisonEntity;
import uk.gov.hmcts.opal.entity.PrisonLegacyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles("integration")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@MockitoSpyBean(types = DynamicConfigService.class)
@Transactional
@JiraStory("PO-11025")
@JiraEpic("PO-10769")
class PrisonsApiControllerIntegrationTest extends AbstractIntegrationTest {

    private static final String URL = "/prisons";
    private static final String SHARED_PRISON_NAME = "Shared Fixture Prison";

    private final DynamicConfigService dynamicConfigService;
    private long prisonId;

    @PersistenceContext
    private EntityManager entityManager;

    PrisonsApiControllerIntegrationTest(DynamicConfigService dynamicConfigService) {
        this.dynamicConfigService = dynamicConfigService;
    }

    @Override
    @BeforeEach
    public void beforeEach() {
        // Prison retrieval uses the Testcontainers database in both modes.
        clearCaches();
    }

    @BeforeEach
    void setUpPrison() {
        PrisonEntity prison = PrisonEntity.builder()
            .name("Integration Prison")
            .addressLine1("Line 1")
            .addressLine2("Line 2")
            .addressLine3("Line 3")
            .addressLine4("Line 4")
            .addressLine5("Line 5")
            .postcode("IP1 1AA")
            .build();
        entityManager.persist(prison);
        entityManager.flush();
        prisonId = prison.getPrisonId();
    }

    @Test
    @JiraStory("PO-11025")
    @JiraEpic("PO-10769")
    @JiraTestKey("PO-11025")
    void shouldGetPrisonById() throws Exception {
        mockMvc.perform(get(URL + "/" + prisonId))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.prison_id").value(prisonId))
            .andExpect(jsonPath("$.name").value("Integration Prison"))
            .andExpect(jsonPath("$.address_line_1").value("Line 1"))
            .andExpect(jsonPath("$.address_line_4").value("Line 4"))
            .andExpect(jsonPath("$.address_line_5").value("Line 5"))
            .andExpect(jsonPath("$.postcode").value("IP1 1AA"));
    }

    @ParameterizedTest(name = "legacy={0}, business_unit={1}")
    @CsvSource({"false,", "true,", "true,31881", "true,31882", "true,31883"})
    @JiraStory("PO-11025")
    @JiraEpic("PO-10769")
    @JiraTestKey("PO-11025")
    void shouldReturnPrisonReferenceData(boolean legacyMode, Short businessUnit) throws Exception {
        final Map<Short, Long> legacyPrisonIds = setUpLegacyPrisons();
        doReturn(legacyMode).when(dynamicConfigService).isLegacyMode();
        MockHttpServletRequestBuilder request = get(URL);
        if (businessUnit != null) {
            request.queryParam("business_unit", businessUnit.toString());
        }
        String response = mockMvc.perform(request)
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andReturn().getResponse().getContentAsString();
        JsonNode body = objectMapper.readTree(response);
        assertGet200JsonResponseMatchesBundledSpec(body, URL);
        JsonNode prisons = body.path("prisons");
        assertThat(body.path("count").intValue()).isEqualTo(prisons.size());

        List<Long> ids = prisons.valueStream().map(row -> row.path("prison_id").longValue()).toList();
        if (!legacyMode) {
            assertThat(ids).contains(prisonId).doesNotContainAnyElementsOf(legacyPrisonIds.values());
            assertThat(prisons.valueStream().filter(row -> row.path("prison_id").longValue() == prisonId)
                .map(row -> row.path("name").stringValue())).containsExactly("Integration Prison");
        } else if (businessUnit == null) {
            List<Long> allLegacyIds = entityManager
                .createQuery("select p.prisonId from PrisonLegacyEntity p", Long.class)
                .getResultList();
            assertThat(ids).containsExactlyInAnyOrderElementsOf(allLegacyIds)
                .containsAll(legacyPrisonIds.values()).doesNotContain(prisonId);
        } else if (!legacyPrisonIds.containsKey(businessUnit)) {
            assertThat(ids).isEmpty();
        } else {
            assertThat(ids).containsExactly(legacyPrisonIds.get(businessUnit));
            assertThat(prisons.get(0).path("name").stringValue()).isEqualTo(SHARED_PRISON_NAME);
        }
    }

    private Map<Short, Long> setUpLegacyPrisons() {
        BusinessUnitEntity firstUnit = persistBusinessUnit((short) 31881, "P8A1");
        BusinessUnitEntity secondUnit = persistBusinessUnit((short) 31882, "P8B2");
        persistBusinessUnit((short) 31883, "P8C3");
        PrisonLegacyEntity firstPrison = persistLegacyPrison(firstUnit, "PTA1");
        PrisonLegacyEntity secondPrison = persistLegacyPrison(secondUnit, "PTB2");
        entityManager.flush();
        return Map.of(firstUnit.getBusinessUnitId(), firstPrison.getPrisonId(),
            secondUnit.getBusinessUnitId(), secondPrison.getPrisonId());
    }

    private BusinessUnitEntity persistBusinessUnit(short id, String code) {
        // Hibernate binds the enum as varchar, so seed the business unit with a PostgreSQL enum literal.
        jdbcTemplate.update("""
            INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
            VALUES (?, ?, ?, 'Area')
            """, id, "Legacy Prison Test Unit " + id, code);
        return entityManager.getReference(BusinessUnitEntity.class, id);
    }

    private PrisonLegacyEntity persistLegacyPrison(BusinessUnitEntity unit, String code) {
        PrisonLegacyEntity prison = PrisonLegacyEntity.builder()
            .businessUnit(unit)
            .prisonCode(code)
            .name(SHARED_PRISON_NAME)
            .addressLine1("Test Address")
            .build();
        entityManager.persist(prison);
        return prison;
    }
}
