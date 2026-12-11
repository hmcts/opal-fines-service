package uk.gov.hmcts.opal.service.filehandler;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.release.Release1CEnabled;

@Import(AbstractFileHandlerIntegrationTest.WireMockConfiguration.class)
@TestPropertySource(properties = {
    "opal.interface-jobs.service-bus.consumer-enabled=false",
    "opal.report.service-bus.consumer-enabled=false"
})
public abstract class AbstractFileHandlerIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {

    protected static WireMockServer wireMockServer;

    @DynamicPropertySource
    static synchronized void configureFileHandlerProperties(DynamicPropertyRegistry registry) {
        if (wireMockServer == null || !wireMockServer.isRunning()) {
            wireMockServer = new WireMockServer(wireMockConfig().dynamicPort());
            wireMockServer.start();
        }
        registry.add("opal.common.system-users.token-url", wireMockServer::baseUrl);
        registry.add("file-handler.service.url", wireMockServer::baseUrl);
    }

    @BeforeEach
    protected void resetFileHandlerWireMock() {
        wireMockServer.resetAll();
    }

    @TestConfiguration
    static class WireMockConfiguration {
        @Bean(destroyMethod = "stop")
        WireMockServer fileHandlerWireMockServer() {
            return wireMockServer;
        }
    }
}
