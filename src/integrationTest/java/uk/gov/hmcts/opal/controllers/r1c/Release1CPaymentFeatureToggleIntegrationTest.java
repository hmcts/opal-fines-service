package uk.gov.hmcts.opal.controllers.r1c;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.hmcts.opal.controllers.shared.AbstractFeatureToggleIntegrationTest;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

/**
 * Verifies that all Release 1C Payment endpoints guarded by @FeatureToggle return 404 when the release-1c-payment
 * flag is disabled.
 */
@ActiveProfiles({"integration"})
@Slf4j(topic = "opal.Release1CPaymentFeatureToggleIntegrationTest")
@DisplayName("Release 1C Payment - returns 404 when flag is disabled")
@Tag("ExtendedTest")
@TestPropertySource(properties = {
    "launchdarkly.default-flag-values.release-1c-payment=false"
})
class Release1CPaymentFeatureToggleIntegrationTest extends AbstractFeatureToggleIntegrationTest {

    private static final String OUTSTANDING_AUTO_PAYMENT_PATH = "/business-units/outstanding-auto-payment-count";
    private static final String INTERFACE_JOBS_PATH = "/testing-support/interface-jobs";
    private static final String COURT_FEES_PATH = "/court-fees";
    private static final String DEFENDANT_ACCOUNTS_MASTER_PATH = "/defendant-accounts/%d/master";
    private static final String TILLS_PATH = "/tills";
    private static final String VALID_TILLS_REQUEST = """
        {
          "business_unit_id": 3630,
          "payments_in": [
            {
              "defendant_account_id": 1,
              "payment_details": {
                "amount": 12.34,
                "method": "NC",
                "destination_type": "F",
                "allocation_type": "FULL"
              },
              "additional_information": {
                "payment_received_from": "D"
              }
            }
          ]
        }
        """;

    static Stream<Arguments> release1cPaymentEndpoints() {
        return Stream.of(
            endpoint("GET " + OUTSTANDING_AUTO_PAYMENT_PATH, get(OUTSTANDING_AUTO_PAYMENT_PATH)),
            endpoint("DELETE " + INTERFACE_JOBS_PATH, delete(INTERFACE_JOBS_PATH).queryParam("ids", "1")),
            endpoint("GET " + COURT_FEES_PATH, get(COURT_FEES_PATH).queryParam("business_unit_id", "953")),
            endpoint("DELETE " + INTERFACE_JOBS_PATH, delete(INTERFACE_JOBS_PATH).queryParam("ids", "1")),
            endpoint("GET " + DEFENDANT_ACCOUNTS_MASTER_PATH, get(DEFENDANT_ACCOUNTS_MASTER_PATH.formatted(1))),
            endpoint("DELETE " + INTERFACE_JOBS_PATH, delete(INTERFACE_JOBS_PATH).queryParam("ids", "1")),
            args("POST " + TILLS_PATH, withAuthAndJson(post(TILLS_PATH)
                .content(VALID_TILLS_REQUEST))
                .accept(MediaType.valueOf("application/json+problem"))));
    }

    private static Arguments endpoint(String description, MockHttpServletRequestBuilder request) {
        return args(description, withAuth(request));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("release1cPaymentEndpoints")
    @DisplayName("should return 404 Not Found")
    @JiraStory("PO-2470")
    @JiraStory("PO-2578")
    @JiraEpic("PO-2468")
    void shouldReturn404When1cPaymentIsDisabled(String description, MockHttpServletRequestBuilder request)
        throws Exception {
        log.debug("Testing feature-disabled 404 for: {}", description);
        mockMvc.perform(request)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.title").value("Feature Disabled"));
    }
}
