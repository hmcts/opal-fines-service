package uk.gov.hmcts.opal.service.filehandler;

import static com.github.tomakehurst.wiremock.client.WireMock.badRequest;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.matching.StringValuePattern;
import feign.FeignException;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.TestContainerConfig;
import uk.gov.hmcts.opal.common.exception.DownstreamServiceUnavailableException;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserEnum;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.GetInterfaceFiles200Response;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.InterfaceFileEnum;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.InterfaceFileObject;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.InterfaceFileObject.DomainEnum;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.InterfaceFileTypeEnum;
import uk.gov.hmcts.opal.filehandler.generated.InterfaceFile.model.StatusEnum;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@Slf4j(topic = "opal.FileHandlerAPIServiceIntegrationTest")
@DisplayName("FileHandler API Service Integration Test")
public class FileHandlerAPIServiceIntegrationTest extends AbstractIntegrationTest {

    private static final String WIREMOCK_SCENARIO = "GET FileHandler service test";
    private static final String WIREMOCK_STATE_ERROR = "Downstream error";
    private static final String WIREMOCK_STATE_NOT_FOUND = "Not found";

    @Autowired
    private FileHandlerAPIService fileHandlerAPIService;

    private final Map<String, String> userAuthToken = Map.of(
        "token_type", "Bearer",
        "access_token", "token-value"
    );

    private final InterfaceFileObject interfaceFileObject = InterfaceFileObject.builder()
        .interfaceFileId(0L)
        .fileName("filename")
        .checksum("00000000000000000000000000000000")
        .filestoreUuid(UUID.fromString("00000000-0000-0000-0000-000000000000"))
        .source(InterfaceFileEnum.NATWEST)
        .target(InterfaceFileEnum.OPAL)
        .status(StatusEnum.SUCCESS)
        .type(InterfaceFileTypeEnum.SOURCE)
        .domain(DomainEnum.FILE_HANDLER)
        .createdDatetime(LocalDateTime.of(2026, 9, 24, 11, 0, 0))
        .build();

    private final GetInterfaceFiles200Response getInterfaceFiles200Response = GetInterfaceFiles200Response.builder()
        .numberOfResults(1)
        .interfaceFiles(List.of(interfaceFileObject))
        .build();

    @RegisterExtension
    static WireMockExtension wireMockServer = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("opal.common.system-users.token-url", wireMockServer::baseUrl);
        registry.add("file-handler.service.url", wireMockServer::baseUrl);
    }

    @BeforeEach
    public void beforeEach() {
        URI legacyGatewayUri = URI.create(TestContainerConfig.legacyGatewayUrl());
        WireMock.configureFor(legacyGatewayUri.getHost(), legacyGatewayUri.getPort());
        try {
            WireMock.reset();
        } catch (RuntimeException ex) {
            log.debug("Skipping WireMock reset because legacy gateway is unavailable at {}",
                TestContainerConfig.legacyGatewayUrl(), ex);
        }
        // System user auth

        wireMockServer.stubFor(post(urlEqualTo("/"))
            .inScenario(WIREMOCK_SCENARIO)
            .willReturn(okJson(objectMapper.writeValueAsString(userAuthToken))));

        // Success'
        StringValuePattern matchingToken = matching("^Bearer [a-zA-Z.0-9\\-]+$");
        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0/content"))
            .inScenario(WIREMOCK_SCENARIO)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(okJson(objectMapper.writeValueAsString(interfaceFileObject))));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0"))
            .inScenario(WIREMOCK_SCENARIO)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(okJson(objectMapper.writeValueAsString(interfaceFileObject))));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files"))
            .inScenario(WIREMOCK_SCENARIO)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(okJson(objectMapper.writeValueAsString(getInterfaceFiles200Response))));

        wireMockServer.stubFor(post(urlEqualTo("/interface-files"))
            .inScenario(WIREMOCK_SCENARIO)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(okJson(objectMapper.writeValueAsString(interfaceFileObject))));

        // Errors

        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0/content"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_ERROR)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(badRequest()));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0/content"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_NOT_FOUND)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(notFound()));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_ERROR)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(badRequest()));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files/0"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_NOT_FOUND)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(notFound()));

        wireMockServer.stubFor(get(urlEqualTo("/interface-files"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_ERROR)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(badRequest()));

        wireMockServer.stubFor(post(urlEqualTo("/interface-files"))
            .inScenario(WIREMOCK_SCENARIO)
            .whenScenarioStateIs(WIREMOCK_STATE_ERROR)
            .withHeader(HttpHeaders.AUTHORIZATION, matchingToken)
            .willReturn(badRequest()));
    }

    @Test
    @DisplayName("Correctly calls FileHandler endpoint with auth header - getInterfaceFiles")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFileContent_success() throws IOException {
        var response = fileHandlerAPIService.getInterfaceFileContent(SystemUserEnum.OPAL_SYSTEM_USER, 0L);

        var responseObject = objectMapper.readValue(
            response.getContentAsString(StandardCharsets.UTF_8), InterfaceFileObject.class);

        assertEquals(responseObject, interfaceFileObject);

        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo("/interface-files/0/content")));
    }

    @Test
    @DisplayName("Correctly calls FileHandler endpoint with auth header - getInterfaceFile")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFile_success() {
        var response = fileHandlerAPIService.getInterfaceFile(SystemUserEnum.OPAL_SYSTEM_USER, 0L);

        assertEquals(response, interfaceFileObject);

        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo("/interface-files/0")));
    }

    @Test
    @DisplayName("Correctly calls FileHandler endpoint with auth header - getInterfaceFileContent")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFiles_success() {
        var params = GetInterfaceFilesParams.builder().build();
        var response = fileHandlerAPIService.getInterfaceFiles(SystemUserEnum.OPAL_SYSTEM_USER, params);

        assertEquals(response, getInterfaceFiles200Response);

        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo("/interface-files")));
    }

    @Test
    @DisplayName("Correctly calls FileHandler endpoint with auth header - addInterfaceFile")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void addInterfaceFile_success() {
        var response = fileHandlerAPIService.addInterfaceFile(SystemUserEnum.OPAL_SYSTEM_USER, null, null);

        assertEquals(response, interfaceFileObject);

        wireMockServer.verify(1, postRequestedFor(urlEqualTo("/interface-files")));
    }


    @Test
    @DisplayName("Handles downstream error FileHandler - addInterfaceFile")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void addInterfaceFile_downstreamError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_ERROR);

        assertThrows(
            DownstreamServiceUnavailableException.class,
            () -> fileHandlerAPIService.addInterfaceFile(SystemUserEnum.OPAL_SYSTEM_USER, null, null));
    }


    @Test
    @DisplayName("Handles downstream error FileHandler - getInterfaceFiles")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFiles_downstreamError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_ERROR);

        assertThrows(
            DownstreamServiceUnavailableException.class,
            () -> fileHandlerAPIService.getInterfaceFiles(
                SystemUserEnum.OPAL_SYSTEM_USER, GetInterfaceFilesParams.builder().build()));
    }

    @Test
    @DisplayName("Handles downstream error FileHandler - getInterfaceFile")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFile_downstreamError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_ERROR);

        assertThrows(
            DownstreamServiceUnavailableException.class,
            () -> fileHandlerAPIService.getInterfaceFile(SystemUserEnum.OPAL_SYSTEM_USER, 0L));
    }

    @Test
    @DisplayName("Handles downstream error FileHandler - getInterfaceFileContent")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFileContent_downstreamError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_ERROR);

        assertThrows(
            DownstreamServiceUnavailableException.class,
            () -> fileHandlerAPIService.getInterfaceFileContent(SystemUserEnum.OPAL_SYSTEM_USER, 0L));
    }

    @Test
    @DisplayName("Handles not found error FileHandler - getInterfaceFile")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFile_notFoundError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_NOT_FOUND);

        assertThrows(
            FeignException.NotFound.class,
            () -> fileHandlerAPIService.getInterfaceFile(SystemUserEnum.OPAL_SYSTEM_USER, 0L));
    }

    @Test
    @DisplayName("Handles not found error FileHandler - getInterfaceFileContent")
    @JiraStory("PO-6497")
    @JiraEpic("PO-3497")
    void getInterfaceFileContent_notFoundError() {
        wireMockServer.setScenarioState(WIREMOCK_SCENARIO, WIREMOCK_STATE_NOT_FOUND);

        assertThrows(
            FeignException.NotFound.class,
            () -> fileHandlerAPIService.getInterfaceFileContent(SystemUserEnum.OPAL_SYSTEM_USER, 0L));
    }

}
