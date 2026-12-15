package uk.gov.hmcts.opal.controllers.r1b;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.testutil.JsonErrorAssertions.expectError;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.hmcts.opal.AbstractIntegrationWithSecurityTest;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

class DefendantAccountHeaderSummarySecurityTest extends AbstractIntegrationWithSecurityTest
    implements Release1CEnabled {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "Bearer invalid-token")
    @JiraStory("PO-12510")
    @JiraEpic("PO-12491")
    void rejectsMissingOrInvalidAccessToken(String authorization) throws Exception {
        MockHttpServletRequestBuilder request = get("/defendant-accounts/77/header-summary").accept(APPLICATION_JSON);
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }

        mockMvc.perform(request)
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
            .andExpect(expectError(HttpStatus.UNAUTHORIZED, "Unauthorized",
                "You are not authorized to access this resource", "https://hmcts.gov.uk/problems/unauthorized"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                .doesNotContain("\"trace\"", "\"stackTrace\"", "invalid-token"));
    }
}
