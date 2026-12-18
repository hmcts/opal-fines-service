package uk.gov.hmcts.opal.controllers.shared;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.PersistenceException;
import jakarta.persistence.QueryTimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uk.gov.hmcts.opal.common.user.authentication.exception.CommonGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggleAspect;
import uk.gov.hmcts.opal.controllers.AbstractWebMvcIntegrationTest;
import uk.gov.hmcts.opal.controllers.InterfaceJobsApiController;
import uk.gov.hmcts.opal.generated.model.InterfaceJobsProcessRequest;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.InterfaceJobProcessedFileSummaryService;
import uk.gov.hmcts.opal.service.opal.InterfaceJobService;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@WebMvcTest(
    controllers = InterfaceJobsApiController.class,
    excludeFilters = @Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {CommonGlobalExceptionHandler.class, FeatureToggleAspect.class}
    )
)
@Import({InterfaceJobsApiController.class, JsonSchemaValidationService.class, OpalGlobalExceptionHandler.class})
@DisplayName("Interface Jobs Error Response Integration Tests")
class InterfaceJobsResponseTest extends AbstractWebMvcIntegrationTest implements Release1CEnabled {

    private static final String PROCESS_URL = "/interface-jobs/process";
    private static final long JOB_ID = 123L;
    private static final String SUMMARY_URL = "/interface-jobs/" + JOB_ID + "/processed-file-summary";
    private static final String AUTH_HEADER = "Bearer integration-test-token";
    private static final String REQUEST = """
        {
          "interface_jobs": [
            {
              "interface_job_id": 990001,
              "business_unit_id": 77,
              "override_inhibits": true
            }
          ]
        }
        """;

    @MockitoBean
    private InterfaceJobService interfaceJobService;

    @MockitoBean
    private DynamicConfigService dynamicConfigService;

    @MockitoBean
    private InterfaceJobProcessedFileSummaryService processedFileSummaryService;

    @Test
    @DisplayName("PO-2593 - Database timeout returns 408")
    @JiraStory("PO-2593")
    @JiraEpic("PO-2468")
    void processJobs_returnsRequestTimeoutForDatabaseTimeout() throws Exception {
        doThrow(new QueryTimeoutException("database timeout"))
            .when(interfaceJobService).process(any(InterfaceJobsProcessRequest.class));

        mockMvc.perform(post(PROCESS_URL)
                .header(AUTHORIZATION, AUTH_HEADER)
                .contentType(APPLICATION_JSON)
                .content(REQUEST))
            .andExpect(status().isRequestTimeout())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(408))
            .andExpect(jsonPath("$.retriable").value(true));
    }

    @Test
    @DisplayName("PO-2593 - Persistence failure returns 500")
    @JiraStory("PO-2593")
    @JiraEpic("PO-2468")
    void processJobs_returnsInternalServerErrorForPersistenceFailure() throws Exception {
        doThrow(new PersistenceException("database failure"))
            .when(interfaceJobService).process(any(InterfaceJobsProcessRequest.class));

        mockMvc.perform(post(PROCESS_URL)
                .header(AUTHORIZATION, AUTH_HEADER)
                .contentType(APPLICATION_JSON)
                .content(REQUEST))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.retriable").value(false));
    }

    @ParameterizedTest(name = "Processed-file summary returns {1} for {0}")
    @MethodSource("processedFileSummaryFailures")
    @JiraStory("PO-2576")
    @JiraEpic("PO-2468")
    void summaryReturnsProblemForServiceFailure(RuntimeException failure, HttpStatus expectedStatus)
        throws Exception {

        when(processedFileSummaryService.getProcessedFileSummary(JOB_ID)).thenThrow(failure);

        mockMvc.perform(get(SUMMARY_URL).header(AUTHORIZATION, AUTH_HEADER).accept(APPLICATION_JSON))
            .andExpect(status().is(expectedStatus.value()))
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus.value()));
    }

    private static Stream<Arguments> processedFileSummaryFailures() {
        return Stream.of(
            Arguments.of(new QueryTimeoutException("database timeout"), HttpStatus.REQUEST_TIMEOUT),
            Arguments.of(new DataAccessResourceFailureException("database unavailable"),
                HttpStatus.SERVICE_UNAVAILABLE),
            Arguments.of(new IllegalStateException("inconsistent summary data"), HttpStatus.INTERNAL_SERVER_ERROR));
    }
}
