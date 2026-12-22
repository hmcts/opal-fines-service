package uk.gov.hmcts.opal.controllers.r1b;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.support.SpyInvocationSupport.countInvocationsByMethodName;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles("integration")
@DisplayName("Enforcer mode cache integration tests")
@TestPropertySource(properties = "opal.testing-support-endpoints.enabled=false")
@Sql(scripts = "classpath:db/insertData/insert_opal_enforcer_alignment.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_opal_enforcer_alignment.sql", executionPhase = AFTER_TEST_CLASS)
@Isolated
class EnforcerModeCacheIntegrationTest extends AbstractIntegrationTest {

    @MockitoBean
    private DynamicConfigService dynamicConfigService;

    @MockitoSpyBean
    private OpalEnforcerRepository repository;

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @DisplayName("Enforcer reference data stays sorted and cached separately when the mode changes")
    void referenceDataIsSortedCachedAndSeparatedByMode() throws Exception {
        when(dynamicConfigService.isLegacyMode()).thenReturn(false);
        clearInvocations(repository);
        String first = referenceData();
        assertThat(referenceData()).isEqualTo(first);
        assertThat(countInvocationsByMethodName(repository, "findAll")).isEqualTo(1);
        var body = objectMapper.readTree(first);
        assertThat(body.get("count").asInt()).isEqualTo(2);
        assertThat(body.at("/refData/0/enforcer_code").asInt()).isEqualTo(31001);
        assertThat(body.at("/refData/1/enforcer_code").asInt()).isEqualTo(31002);
        assertThat(body.at("/refData/0/enforcer_id").isMissingNode()).isTrue();
        assertGet200JsonResponseMatchesBundledSpec(body, "/enforcers");

        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        var legacy = objectMapper.readTree(referenceData());
        assertThat(legacy.get("count").asInt()).isEqualTo(1);
        assertThat(legacy.at("/refData/0/enforcer_id").asLong()).isEqualTo(8831001);
        assertGet200JsonResponseMatchesBundledSpec(legacy, "/enforcers");
        when(dynamicConfigService.isLegacyMode()).thenReturn(false);
        assertThat(referenceData()).isEqualTo(first);
    }

    private String referenceData() throws Exception {
        return mockMvc.perform(get("/enforcers").param("q", "alignment enforcer"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
