package uk.gov.hmcts.opal;

import static uk.gov.hmcts.opal.TestContainerConfig.POSTGRES_CONTAINER;
import static uk.gov.hmcts.opal.TestContainerConfig.REDIS_CONTAINER;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import com.azure.messaging.servicebus.ServiceBusSenderClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.launchdarkly.sdk.server.interfaces.LDClientInterface;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.logging.SecurityEventLoggingService;
import uk.gov.hmcts.opal.common.user.authentication.service.AccessTokenService;
import uk.gov.hmcts.opal.common.user.authorisation.client.service.UserStateClientService;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.repository.ConsolidatedAccountRepository;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.service.MinorCreditorService;
import uk.gov.hmcts.opal.service.SuspenseAccountsSummaryService;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.blobstore.ReportBlobStore;
import uk.gov.hmcts.opal.service.messaging.InterfaceJobQueuePublisher;
import uk.gov.hmcts.opal.service.messaging.ReportQueuePublisherImpl;
import uk.gov.hmcts.opal.service.messaging.TillQueuePublisher;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.MajorCreditorHistoryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorHistoryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.ReportEntryService;
import uk.gov.hmcts.opal.service.report.PreAllocatedCashTillService;
import uk.gov.hmcts.opal.support.UserStateStub;
import uk.gov.hmcts.opal.util.UuidProvider;
import org.springframework.web.client.RestClient;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountHeaderViewRepositoryService;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserAuthenticationService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.repository.BusinessUnitLiteRepository;
import uk.gov.hmcts.opal.repository.CourtLiteRepository;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.CreditorTransactionRepository;
import uk.gov.hmcts.opal.repository.EnforcerRepository;
import uk.gov.hmcts.opal.repository.ImpositionRepository;
import uk.gov.hmcts.opal.repository.MajorCreditorAccountAtAGlanceRepository;
import uk.gov.hmcts.opal.repository.MajorCreditorRepository;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.OffenceRepository;
import uk.gov.hmcts.opal.repository.OpalProsecutorRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.ProsecutorLegacyRepository;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.AlternatePaymentReferenceService;
import uk.gov.hmcts.opal.service.filehandler.FileHandlerAPIService;
import uk.gov.hmcts.opal.service.opal.AmendmentService;
import uk.gov.hmcts.opal.service.opal.DefendantAccountSummaryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.InterfaceJobService;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.gov.hmcts.opal.service.opal.OpalDefendantAccountService;
import uk.gov.hmcts.opal.service.opal.OpalWriteOffCodesService;
import uk.gov.hmcts.opal.service.proxy.DefendantAccountServiceProxy;
import uk.gov.hmcts.opal.service.report.GenericReportService;
import uk.hmcts.zephyr.automation.junit5.extension.ZephyrAutomationExtension;

@SpringBootTest(classes = Application.class)
@ActiveProfiles("integration")
@ContextConfiguration(classes = {TestContainerConfig.class})
@AutoConfigureMockMvc(htmlUnit = @AutoConfigureMockMvc.HtmlUnit(webClient = false, webDriver = false))
@Import({IntegrationSecurityConfiguration.class, RedisIntegrationTestConfiguration.class})
@ExtendWith(ZephyrAutomationExtension.class)
@SuppressWarnings({"java:S6813", "SpringJavaInjectionPointsAutowiringInspection"})
public abstract class AbstractIntegrationTest {

    @MockitoSpyBean(name = "interfaceJobPublisherJmsTemplate")
    protected JmsTemplate transactionalPublisherJmsTemplate;

    @MockitoSpyBean
    protected OpalWriteOffCodesService writeOffCodesService;

    @MockitoSpyBean
    protected DefendantAccountHeaderViewRepositoryService headerViewRepositoryService;

    @MockitoSpyBean
    protected SystemUserAuthenticationService systemUserAuthenticationService;

    @MockitoBean
    protected Clock clock;

    @MockitoBean
    protected LoggingService loggingService;

    @MockitoSpyBean
    protected SecurityEventLoggingService securityEventLoggingService;

    @MockitoSpyBean
    protected UserStateService userStateService;

    @MockitoSpyBean
    protected AccessTokenService accessTokenService;

    @MockitoSpyBean
    protected ConsolidatedAccountRepository consolidatedAccountRepository;

    @MockitoSpyBean
    protected DynamicConfigService dynamicConfigService;

    @MockitoBean
    protected InterfaceJobQueuePublisher interfaceJobQueuePublisher;

    @MockitoBean
    protected LDClientInterface ldClient;

    @MockitoSpyBean
    protected MajorCreditorHistoryPdplLoggingService pdplLoggingService;

    @MockitoSpyBean
    protected MinorCreditorHistoryPdplLoggingService historyPdplLoggingService;

    @MockitoSpyBean
    protected MinorCreditorService minorCreditorService;

    @MockitoSpyBean
    protected PreAllocatedCashTillService preAllocatedCashTillService;

    @MockitoSpyBean
    protected ReportBlobStore blobStore;

    @MockitoSpyBean
    protected ReportEntryService reportEntryService;

    @MockitoBean
    protected ReportQueuePublisherImpl reportQueuePublisher;

    @MockitoBean
    protected ServiceBusSenderClient senderClient;

    @MockitoSpyBean
    protected SuspenseAccountsSummaryService suspenseAccountsSummaryService;

    @MockitoBean
    protected TillQueuePublisher publisher;

    @MockitoSpyBean
    protected UserStateClientService userStateClientService;

    @MockitoSpyBean
    protected UuidProvider uuidProvider;

    @MockitoSpyBean
    protected AlternatePaymentReferenceService alternatePaymentReferenceService;

    @MockitoSpyBean
    protected AmendmentService amendmentService;

    @MockitoSpyBean
    protected BusinessUnitLiteRepository businessUnitLiteRepository;

    @MockitoSpyBean
    protected CourtLiteRepository courtLiteRepository;

    @MockitoSpyBean
    protected CreditorAccountRepository creditorAccountRepository;

    @MockitoSpyBean
    protected CreditorTransactionRepository creditorTransactionRepository;

    @MockitoSpyBean
    protected DefendantAccountServiceProxy defendantAccountServiceProxy;

    @MockitoSpyBean
    protected DefendantAccountSummaryPdplLoggingService defendantAccountSummaryPdplLoggingService;

    @MockitoSpyBean
    protected EnforcerRepository enforcerRepository;

    @MockitoSpyBean
    protected FeatureToggleApi featureToggleApi;

    @MockitoSpyBean
    protected FileHandlerAPIService fileHandlerAPIService;

    @MockitoSpyBean
    protected GatewayService gatewayService;

    @MockitoSpyBean
    protected GenericReportService genericReportService;

    @MockitoSpyBean
    protected ImpositionRepository impositionRepository;

    @MockitoSpyBean
    protected InterfaceJobService interfaceJobService;

    @MockitoSpyBean
    protected JsonSchemaValidationService jsonSchemaValidationService;

    @MockitoSpyBean
    protected MajorCreditorAccountAtAGlanceRepository majorCreditorAccountAtAGlanceRepository;

    @MockitoSpyBean
    protected MajorCreditorRepository majorCreditorRepository;

    @MockitoSpyBean
    protected MiscellaneousAccountRepository miscellaneousAccountRepository;

    @MockitoSpyBean
    protected OffenceRepository offenceRepository;

    @MockitoSpyBean
    protected OpalDefendantAccountService opalDefendantAccountService;

    @MockitoSpyBean
    protected OpalProsecutorRepository opalProsecutorRepository;

    @MockitoSpyBean
    protected PartyRepository partyRepository;

    @MockitoSpyBean
    protected PaymentInRepository paymentInRepository;

    @MockitoSpyBean
    protected ProsecutorLegacyRepository prosecutorLegacyRepository;

    @MockitoSpyBean
    protected RestClient restClient;

    @MockitoSpyBean
    protected ResultLegacyRepository resultLegacyRepository;

    @MockitoSpyBean
    protected TillRepository tillRepository;

    protected static final String OVER_LONG_VERSION = "9223372036854775808";
    protected static final String OVER_LONG_VERSION_ETAG = "\"" + OVER_LONG_VERSION + "\"";

    protected final Logger log = LoggerFactory.getLogger(getClass());

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    // Limit JdbcTemplate use to narrow test setup or persistence-side-effect checks.
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected DefendantAccountRepository defendantAccountRepository;

    @Autowired
    private CacheManager cacheManager;

    protected UserStateStub userStateStub;

    public void clearCaches() {
        cacheManager.getCacheNames().forEach(name -> {
            var cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        });
    }

    @BeforeEach
    protected void configureDefaultClock() {
        doAnswer(invocation -> Instant.now()).when(clock).instant();
        doReturn(ZoneOffset.UTC).when(clock).getZone();
        doAnswer(invocation -> clock.instant().toEpochMilli()).when(clock).millis();
        doAnswer(invocation -> clockInZone(invocation.getArgument(0)))
            .when(clock).withZone(any());
    }

    private Clock clockInZone(ZoneId zone) {
        ZoneId targetZone = Objects.requireNonNull(zone);
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return targetZone;
            }

            @Override
            public Clock withZone(ZoneId newZone) {
                return clockInZone(newZone);
            }

            @Override
            public Instant instant() {
                return clock.instant();
            }
        };
    }

    @BeforeEach
    public void beforeEach() {
        clearCaches();
        resetWireMock();
        userStateStub = createUserStateStub();
        doReturn(true).when(loggingService).personalDataAccessLogAsync(any());
    }

    private void resetWireMock() {
        URI legacyGatewayUri = URI.create(TestContainerConfig.legacyGatewayUrl());
        WireMock.configureFor(legacyGatewayUri.getHost(), legacyGatewayUri.getPort());
        try {
            WireMock.reset();
        } catch (RuntimeException ex) {
            log.debug("Skipping WireMock reset because legacy gateway is unavailable at {}",
                TestContainerConfig.legacyGatewayUrl(), ex);
        }
    }

    protected UserStateStub createUserStateStub() {
        return new UserStateStub();
    }

    protected Integer defendantAccountVersionFor(long defendantAccountId) {
        return defendantAccountRepository.findById(defendantAccountId)
            .map(defendantAccount -> defendantAccount.getVersionNumber().intValue())
            .orElseThrow();
    }

    // Dynamically register properties to configure the datasource
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES_CONTAINER::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES_CONTAINER::getUsername);
        registry.add("spring.datasource.password", POSTGRES_CONTAINER::getPassword);
        registry.add("spring.data.redis.url", REDIS_CONTAINER::getRedisURI);
        registry.add("legacy-gateway.url", TestContainerConfig::legacyGatewayUrl);
        registry.add("opal.report.storage.connection-string", TestContainerConfig::azuriteConnectionString);
    }
}
