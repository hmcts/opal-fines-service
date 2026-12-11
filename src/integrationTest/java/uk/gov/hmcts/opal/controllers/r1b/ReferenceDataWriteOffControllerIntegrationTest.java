package uk.gov.hmcts.opal.controllers.r1b;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.AbstractIntegrationWithSecurityTest;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@Isolated
@TestPropertySource(properties = RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY + "=true")
class ReferenceDataWriteOffControllerIntegrationTest extends AbstractIntegrationWithSecurityTest {

    private static final String PATH = "/write-off-codes";
    private static final String BEARER_SCHEME = "WriteOffCodesAuthentication";

    @BeforeEach
    void stubUserWithoutFinesPermissions() {
        userStateStub.setupWithNoPermissions();
        stubFor(WireMock.get("/opal/v2/users/0/state")
            .willReturn(aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(userStateStub.getUserStateAsJson())));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void returnsFullCatalogueWithoutBusinessPermissions() throws Exception {
        Map<String, JsonNode> entries = catalogue(null);

        assertEntry(entries, "JCAM-A", "Unknown Whereabouts", "ADMIN");
        assertEntry(entries, "REMITT", "Remitted", "JUDICIAL");
        assertEntry(entries, "AMTCON", "Consolidated", "SYSTEM");
        assertEntry(entries, "TRNOUT", "Transferred Out", "SYSTEM");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SYSTEM", "ADMIN,JUDICIAL"})
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void filtersByOneOrMoreCategories(String category) throws Exception {
        assertThat(catalogue(category).values())
            .extracting(entry -> entry.path("category").asString())
            .containsOnly(category.split(","));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void repeatedCategoriesDoNotDuplicateReasons() throws Exception {
        assertThat(catalogue("ADMIN,ADMIN")).isEqualTo(catalogue("ADMIN"));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    @Transactional
    @Sql(statements = """
        INSERT INTO write_off_codes (write_off_code_id, reason_description, category)
        VALUES ('NULLCAT', NULL, NULL), ('NULLDESC', NULL, 'Admin');
        """)
    void preservesExplicitNulls() throws Exception {
        Map<String, JsonNode> full = catalogue(null);
        Map<String, JsonNode> admin = catalogue("ADMIN");

        assertThat(full.get("NULLCAT").path("category").isNull()).isTrue();
        assertThat(full.get("NULLCAT").path("reason_description").isNull()).isTrue();
        assertThat(admin.get("NULLDESC").path("reason_description").isNull()).isTrue();
        assertThat(admin).doesNotContainKey("NULLCAT");
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    @Transactional
    @Sql(statements = "DELETE FROM write_off_codes WHERE category = 'System'")
    void returnsAnEmptyArrayWhenNoCategoryMatches() throws Exception {
        assertThat(catalogue("SYSTEM")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "ADMIN,", "ADMIN,,JUDICIAL", "ADMIN,UNKNOWN"})
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void rejectsInvalidFilterValues(String category) throws Exception {
        String body = mockMvc.perform(authenticatedCatalogue().param("category", category))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("UNKNOWN");
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void acceptsRepeatedCategoryQueryParameters() throws Exception {
        assertThat(readCatalogue(authenticatedCatalogue().param("category", "ADMIN", "JUDICIAL")))
            .isEqualTo(catalogue("ADMIN,JUDICIAL"));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void acceptsBracketedCategoryQueryParameters() throws Exception {
        assertThat(readCatalogue(authenticatedCatalogue().param("category[]", "ADMIN", "JUDICIAL")))
            .isEqualTo(catalogue("ADMIN,JUDICIAL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin", "ADM-IN", " admin "})
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void acceptsSpringEnumAliases(String category) throws Exception {
        assertThat(catalogue(category)).isEqualTo(catalogue("ADMIN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {MediaType.TEXT_PLAIN_VALUE, MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void rejectsAnIncompatibleResponseMediaType(String mediaType) throws Exception {
        mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken)
                .accept(MediaType.parseMediaType(mediaType)))
            .andExpect(status().isNotAcceptable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void rejectsMissingInvalidAndExpiredAccessTokens() throws Exception {
        assertUnauthorized(get(PATH));
        assertUnauthorized(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"));
        assertUnauthorized(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken));
    }

    @Test
    @JiraStory("PO-12509")
    @JiraEpic("PO-12491")
    void publishesCsvContract() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Swagger UI")));

        String response = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        JsonNode document = objectMapper.readTree(response);
        JsonNode operation = document.path("paths").path(PATH).path("get");
        JsonNode parameter = operation.path("parameters").get(0);

        assertThat(operation.path("operationId").asString()).isEqualTo("getWriteOffCodes");
        assertThat(operation.path("responses").has("404")).isTrue();
        assertThat(operation.path("security").get(0).has(BEARER_SCHEME)).isTrue();
        assertThat(document.path("components").path("securitySchemes").path(BEARER_SCHEME).path("scheme").asString())
            .isEqualTo("bearer");
        assertThat(parameter.path("name").asString()).isEqualTo("category");
        assertThat(parameter.path("in").asString()).isEqualTo("query");
        assertThat(parameter.path("required").asBoolean(false)).isFalse();
        assertThat(parameter.path("style").asString()).isEqualTo("form");
        assertThat(parameter.path("explode").isBoolean()).isTrue();
        assertThat(parameter.path("explode").asBoolean()).isFalse();
        assertThat(parameter.path("schema").path("type").asString()).isEqualTo("array");
        JsonNode categorySchema = parameter.path("schema").path("items");
        if (categorySchema.has("$ref")) {
            categorySchema = document.at(categorySchema.path("$ref").asString().substring(1));
        }
        assertThat(categorySchema.path("enum").valueStream().map(JsonNode::asString).toList())
            .containsExactlyInAnyOrder("ADMIN", "JUDICIAL", "SYSTEM");
    }

    private Map<String, JsonNode> catalogue(@Nullable String category) throws Exception {
        MockHttpServletRequestBuilder request = authenticatedCatalogue();
        if (category != null) {
            request.param("category", category);
        }
        return readCatalogue(request);
    }

    private Map<String, JsonNode> readCatalogue(MockHttpServletRequestBuilder request) throws Exception {
        String body = mockMvc.perform(request)
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andReturn().getResponse().getContentAsString();

        JsonNode response = objectMapper.readTree(body);
        assertGet200JsonResponseMatchesBundledSpec(response, PATH);
        Map<String, JsonNode> entries = new LinkedHashMap<>();
        for (JsonNode entry : response.path("write_off_codes")) {
            assertThat(entries.put(entry.path("write_off_code_id").asString(), entry)).isNull();
        }
        return entries;
    }

    private MockHttpServletRequestBuilder authenticatedCatalogue() {
        return get(PATH).accept(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken);
    }

    private void assertUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401));
    }

    private static void assertEntry(Map<String, JsonNode> catalogue, String code, String description, String category) {
        assertThat(catalogue).containsKey(code);
        JsonNode entry = catalogue.get(code);
        assertThat(entry.path("reason_description").asString()).isEqualTo(description);
        assertThat(entry.path("category").asString()).isEqualTo(category);
    }
}
