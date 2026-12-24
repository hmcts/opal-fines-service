package uk.gov.hmcts.opal.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import jakarta.persistence.EntityNotFoundException;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.controllers.advice.GlobalExceptionHandler;
import uk.gov.hmcts.opal.generated.model.PrisonsPrison;
import uk.gov.hmcts.opal.generated.model.PrisonsPrisonSummary;
import uk.gov.hmcts.opal.generated.model.PrisonsReferenceDataResponse;
import uk.gov.hmcts.opal.repository.PrisonLegacyRepository;
import uk.gov.hmcts.opal.service.legacy.LegacyPrisonService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.PrisonService;

class PrisonsApiControllerTest {
    private final PrisonService prisonService;
    private final PrisonLegacyRepository legacyRepository;
    private final DynamicConfigService dynamicConfigService;
    private final MockMvc mockMvc;

    PrisonsApiControllerTest() {
        prisonService = mock(PrisonService.class);
        legacyRepository = mock(PrisonLegacyRepository.class);
        dynamicConfigService = mock(DynamicConfigService.class);
        mockMvc = standaloneSetup(new PrisonsApiController(prisonService,
            new LegacyPrisonService(legacyRepository), dynamicConfigService))
            .setControllerAdvice(new GlobalExceptionHandler(), new OpalGlobalExceptionHandler())
            .build();
    }

    @Test
    void getPrisonByIdReturnsPrison() throws Exception {
        // Given
        when(prisonService.getPrisonById(123L)).thenReturn(
            PrisonsPrison.builder().prisonId(123L).name("Test Prison").build());

        // When / Then
        mockMvc.perform(get("/prisons/123"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.prison_id").value(123))
            .andExpect(jsonPath("$.name").value("Test Prison"));

        verify(prisonService).getPrisonById(123L);
    }

    @Test
    void getUnknownPrisonReturnsNotFound() throws Exception {
        // Given
        when(prisonService.getPrisonById(999L))
            .thenThrow(new EntityNotFoundException("Prison not found with id: 999"));

        // When / Then
        mockMvc.perform(get("/prisons/999"))
            .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/prisons", "/prisons?business_unit=26"})
    void getPrisonsInOpalMode(String uri) throws Exception {
        // Given
        when(prisonService.getPrisonsRefData()).thenReturn(PrisonsReferenceDataResponse.builder()
            .count(1)
            .prisons(List.of(PrisonsPrisonSummary.builder().prisonId(123L).name("Test Prison").build()))
            .build());

        // When / Then
        mockMvc.perform(get(URI.create(uri)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.prisons[0].prison_id").value(123))
            .andExpect(jsonPath("$.prisons[0].name").value("Test Prison"));

        verify(prisonService).getPrisonsRefData();
        verifyNoInteractions(legacyRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/prisons", "/prisons?business_unit=", "/prisons?business_unit=%20"})
    void getLegacyPrisonsWithoutFilter(String uri) throws Exception {
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        when(legacyRepository.findAllBy(any(Sort.class)))
            .thenReturn(List.of(new PrisonRow(10L, "Example Prison"), new PrisonRow(20L, "Example Prison")));

        mockMvc.perform(get(URI.create(uri)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(2))
            .andExpect(jsonPath("$.prisons[0].prison_id").value(10))
            .andExpect(jsonPath("$.prisons[0].name").value("Example Prison"))
            .andExpect(jsonPath("$.prisons[1].prison_id").value(20))
            .andExpect(jsonPath("$.prisons[1].name").value("Example Prison"));

        verifyNoInteractions(prisonService);
    }

    @Test
    void getLegacyPrisonsForBusinessUnit() throws Exception {
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        when(legacyRepository.findAllByBusinessUnit_BusinessUnitId(eq((short) 26), any(Sort.class)))
            .thenReturn(List.of(new PrisonRow(20L, "Example Prison")));

        mockMvc.perform(get("/prisons").queryParam("business_unit", "26"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.prisons[0].prison_id").value(20))
            .andExpect(jsonPath("$.prisons[0].name").value("Example Prison"));
    }

    @Test
    void getLegacyPrisonsForUnmatchedBusinessUnit() throws Exception {
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        when(legacyRepository.findAllByBusinessUnit_BusinessUnitId(eq((short) 27), any(Sort.class)))
            .thenReturn(List.of());

        mockMvc.perform(get("/prisons").queryParam("business_unit", "27"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(0))
            .andExpect(jsonPath("$.prisons").isArray())
            .andExpect(jsonPath("$.prisons").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "32768"})
    void rejectInvalidBusinessUnit(String businessUnit) throws Exception {
        mockMvc.perform(get("/prisons").queryParam("business_unit", businessUnit))
            .andExpect(status().isNotAcceptable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(prisonService, legacyRepository);
    }

    private record PrisonRow(Long prisonId, String name) implements PrisonLegacyRepository.Summary {
        @Override
        public Long getPrisonId() {
            return prisonId;
        }

        @Override
        public String getName() {
            return name;
        }
    }
}
