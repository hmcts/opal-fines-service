package uk.gov.hmcts.opal.controllers;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggleAspect;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.controllers.advice.GlobalExceptionHandler;
import uk.gov.hmcts.opal.service.WriteOffRequestValidator;
import uk.gov.hmcts.opal.service.opal.DefendantAccountWriteOffService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@ExtendWith(MockitoExtension.class)
class DefendantAccountWriteOffApiControllerTest {

    private static final String PATH = "/defendant-accounts/81/impositions/write-off";
    private static final String FULL_WRITE_OFF = """
        {"action_type":"full","category":"ADMIN","write_off_code_id":"JCAM-A","write_off_details":"Synthetic"}
        """;

    @Mock
    private DefendantAccountWriteOffService writeOffService;
    @Mock
    private DynamicConfigService dynamicConfigService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var controller = new DefendantAccountWriteOffApiController(
            writeOffService, new WriteOffRequestValidator(), dynamicConfigService);
        mvc = mvcFor(controller);
    }

    @Test
    void returns204WithProcedureVersionForJsonClient() throws Exception {
        when(writeOffService.writeOff(eq(81L), any())).thenReturn(92L);

        mvc.perform(request(FULL_WRITE_OFF).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNoContent())
            .andExpect(header().string("ETag", "\"92\""))
            .andExpect(content().string(""));
    }

    @Test
    void releaseFlagDisabledRejectsDirectRequestsBeforeInvokingService() throws Exception {
        mvcWithReleaseFlag(false).perform(request(FULL_WRITE_OFF))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type", endsWith("feature-disabled")));
        verifyNoInteractions(dynamicConfigService, writeOffService);
    }

    @Test
    void releaseFlagEnabledAllowsTheWriteOff() throws Exception {
        when(writeOffService.writeOff(eq(81L), any())).thenReturn(92L);

        mvcWithReleaseFlag(true).perform(request(FULL_WRITE_OFF))
            .andExpect(status().isNoContent())
            .andExpect(header().string("ETag", "\"92\""));
    }

    @Test
    void doesNotReachServiceInLegacyMode() throws Exception {
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);

        mvc.perform(request(FULL_WRITE_OFF)).andExpect(status().isNotFound());
        verifyNoInteractions(writeOffService);
    }

    @Test
    void invalidJsonGetsSafeProblemDetailsWithoutInvokingService() throws Exception {
        mvc.perform(request("{\"write_off_details\":"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.type", endsWith("message-not-readable")))
            .andExpect(jsonPath("$.detail").value("The request body could not be read. It may be missing or invalid JSON."));
        verifyNoInteractions(writeOffService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"57P01", "57P02", "57P03"})
    void returns503ForPostgreSqlStartupOrShutdown(String sqlState) throws Exception {
        when(writeOffService.writeOff(eq(81L), any())).thenThrow(
            new DataAccessResourceFailureException("Synthetic failure", new SQLException("Synthetic SQL", sqlState)));

        mvc.perform(request(FULL_WRITE_OFF)).andExpect(status().isServiceUnavailable());
    }

    @ParameterizedTest
    @CsvSource({
        "400,The write-off request is invalid.",
        "409,The account version is stale.",
        "422,The account is not eligible for write-off.",
        "422,A write-off amount exceeds the outstanding balance of a selected imposition."
    })
    void usesSharedProblemDetailsForProcedureOutcomes(int httpStatus, String detail) throws Exception {
        when(writeOffService.writeOff(eq(81L), any())).thenThrow(
            new ResponseStatusException(HttpStatus.valueOf(httpStatus), detail));

        mvc.perform(request(FULL_WRITE_OFF))
            .andExpect(status().is(httpStatus))
            .andExpect(jsonPath("$.type", endsWith("response-status")))
            .andExpect(jsonPath("$.detail").value(detail));
    }

    private MockMvc mvcWithReleaseFlag(boolean enabled) {
        var featureToggleApi = mock(FeatureToggleApi.class);
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_WRITE_OFF, RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY, false)).thenReturn(enabled);
        var controller = new DefendantAccountWriteOffApiController(
            writeOffService, new WriteOffRequestValidator(), dynamicConfigService);
        var factory = new AspectJProxyFactory(controller);
        factory.setProxyTargetClass(true);
        factory.addAspect(new FeatureToggleAspect(featureToggleApi));
        return mvcFor(factory.getProxy());
    }

    private static MockMvc mvcFor(DefendantAccountWriteOffApiController controller) {
        return MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler(), new OpalGlobalExceptionHandler())
            .build();
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post(PATH).header("If-Match", "\"7\"").contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
