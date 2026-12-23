package uk.gov.hmcts.opal.service.legacy;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClientsConfiguration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.common.legacy.client.LegacyGatewayClientConfiguration;
import uk.gov.hmcts.opal.common.legacy.config.LegacyGatewayProperties;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.config.FeignConfiguration;
import uk.gov.hmcts.opal.config.LegacyGatewayConfiguration;
import uk.gov.hmcts.opal.dto.GetDefendantAccountConsolidatedAccountsResult;
import uk.gov.hmcts.opal.dto.legacy.LegacyConsolidatedAccount;
import uk.gov.hmcts.opal.dto.legacy.LegacyConsolidatedAccountIndividualName;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountConsolidatedAccountsResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.exception.DefendantAccountNotFoundException;
import uk.gov.hmcts.opal.generated.model.ConsolidatedAccountDefendantAccount;
import uk.gov.hmcts.opal.mapper.legacy.DefendantAccountHistoryLegacyResponseMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyConsolidatedAccountMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyUpdateDefendantAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.request.UpdateDefendantAccountRequestMapper;
import uk.gov.hmcts.opal.service.opal.CourtService;
import uk.gov.hmcts.opal.service.opal.history.HistoryItemOrderingService;

@ExtendWith(MockitoExtension.class)
class LegacyDefendantAccountConsolidatedAccountsServiceTest {

    @RegisterExtension
    static final WireMockExtension LEGACY_GATEWAY = WireMockExtension.newInstance()
        .options(wireMockConfig().bindAddress("127.0.0.1").dynamicPort())
        .build();

    @Mock
    private GatewayService gatewayService;

    @Mock
    private LegacyGatewayProperties legacyGatewayProperties;

    @Mock
    private CourtService courtService;

    @Mock
    private LegacyLocalJusticeAreaService ljaService;

    @Mock
    private HistoryItemOrderingService historyItemOrderingService;

    @Mock
    private DefendantAccountHistoryLegacyResponseMapper legacyDefendantAccountHistoryResponseMapper;

    @Mock
    private LegacyConsolidatedAccountMapper legacyConsolidatedAccountMapper;

    @Mock
    private UpdateDefendantAccountRequestMapper updateDefendantAccountRequestMapper;

    @Mock
    private LegacyUpdateDefendantAccountResponseMapper legacyUpdateDefendantAccountResponseMapper;

    @InjectMocks
    private LegacyDefendantAccountService legacyDefendantAccountService;

    @Test
    void getConsolidatedAccounts_postsLegacyRequestAndReturnsMappedResponse() {
        LegacyGetDefendantAccountConsolidatedAccountsResponse legacyResponse =
            LegacyGetDefendantAccountConsolidatedAccountsResponse.builder()
                .version(BigInteger.valueOf(7L))
                .consolidatedAccounts(List.of(
                    legacyAccount(233302L, "233302C"),
                    legacyAccount(233301L, "233301C")
                ))
                .build();
        GetDefendantAccountConsolidatedAccountsResult expectedResponse = mappedResponse(7L);

        ArgumentCaptor<LegacyGetDefendantAccountRequest> requestCaptor =
            ArgumentCaptor.forClass(LegacyGetDefendantAccountRequest.class);

        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            requestCaptor.capture(),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null));
        when(legacyConsolidatedAccountMapper.toResponse(legacyResponse)).thenReturn(expectedResponse);

        GetDefendantAccountConsolidatedAccountsResult response =
            legacyDefendantAccountService.getConsolidatedAccounts(233300L);

        verify(gatewayService).postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(requestCaptor.getValue()),
            isNull()
        );

        assertEquals("233300", requestCaptor.getValue().getDefendantAccountId());
        assertSame(expectedResponse, response);
        verify(legacyConsolidatedAccountMapper).toResponse(legacyResponse);
    }

    @Test
    void getConsolidatedAccounts_whenGatewayReturnsEmptyList_returnsEmptyPayload() {
        LegacyGetDefendantAccountConsolidatedAccountsResponse legacyResponse =
            LegacyGetDefendantAccountConsolidatedAccountsResponse.builder()
                .version(BigInteger.valueOf(1L))
                .consolidatedAccounts(List.of())
                .build();
        GetDefendantAccountConsolidatedAccountsResult expectedResponse = mappedResponse(1L);

        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()),
            isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null));
        when(legacyConsolidatedAccountMapper.toResponse(legacyResponse)).thenReturn(expectedResponse);

        GetDefendantAccountConsolidatedAccountsResult response =
            legacyDefendantAccountService.getConsolidatedAccounts(233300L);

        assertSame(expectedResponse, response);
        verify(legacyConsolidatedAccountMapper).toResponse(legacyResponse);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void getConsolidatedAccounts_usesGatewayActionAndMapsLegacyXml(boolean legacyNotFound) {
        String legacyXml = """
            <response>
              <count>1</count>
              <version>1234567890123456789012345678901234567890123456789</version>
              <consolidated_accounts>
                <consolidated_accounts_element>
                  <defendant_account_id>233302</defendant_account_id>
                  <defendant_account_number>233302C</defendant_account_number>
                  <consolidated_account_organisation_flag>false</consolidated_account_organisation_flag>
                  <individual_name>
                    <forenames>Alex</forenames>
                    <surname>Jones</surname>
                  </individual_name>
                  <date_imposed>2026-01-21</date_imposed>
                  <imposed_by>Child Court</imposed_by>
                </consolidated_accounts_element>
              </consolidated_accounts>
            </response>
            """;
        LEGACY_GATEWAY.stubFor(post(urlPathEqualTo("/opal"))
            .withQueryParam("actionType", equalTo("getDefendantAccountConsolidated"))
            .withRequestBody(equalToJson("""
                {"defendant_account_id":"233300"}
                """))
            .willReturn(aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_XML_VALUE)
                .withBody(legacyNotFound ? """
                    <response><error_response><error_code>-20013</error_code>
                    <error_message>Account not found</error_message></error_response></response>
                    """ : legacyXml)));
        if (legacyNotFound) {
            LEGACY_GATEWAY.stubFor(post(urlPathEqualTo("/opal"))
                .withQueryParam("actionType", equalTo("getDefendantAccountHeaderSummary"))
                .withRequestBody(equalToJson("""
                    {"defendant_account_id":"233300"}
                    """))
                .willReturn(aResponse()
                    .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_XML_VALUE)
                    .withBody("""
                        <response><version>1234567890123456789012345678901234567890123456789</version>
                        <has_consolidated_accounts>false</has_consolidated_accounts></response>
                        """)));
        }

        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FeignAutoConfiguration.class))
            .withUserConfiguration(FeignConfiguration.class, FeignClientsConfiguration.class,
                LegacyGatewayClientConfiguration.class, LegacyGatewayConfiguration.class)
            .withPropertyValues(
                "legacy-gateway.feign-enabled=true",
                "legacy-gateway.url=" + LEGACY_GATEWAY.baseUrl() + "/opal",
                "legacy-gateway.username=",
                "legacy-gateway.password=")
            .run(context -> {
                LegacyConsolidatedAccountMapper mapper = Mappers.getMapper(LegacyConsolidatedAccountMapper.class);
                LegacyDefendantAccountService service = new LegacyDefendantAccountService(
                    context.getBean(GatewayService.class), context.getBean(LegacyGatewayProperties.class),
                    courtService, ljaService, historyItemOrderingService, null, null, null,
                    legacyDefendantAccountHistoryResponseMapper, mapper,
                    updateDefendantAccountRequestMapper, legacyUpdateDefendantAccountResponseMapper);

                GetDefendantAccountConsolidatedAccountsResult response = service.getConsolidatedAccounts(233300L);

                assertEquals(new BigInteger("1234567890123456789012345678901234567890123456789"),
                             response.getVersion());
                if (legacyNotFound) {
                    assertEquals(List.of(), response.getPayload());
                    return;
                }
                assertEquals(List.of(233302L), response.getPayload().stream()
                    .map(ConsolidatedAccountDefendantAccount::getAccountId)
                    .toList());
                ConsolidatedAccountDefendantAccount child = response.getPayload().getFirst();
                assertEquals("233302C", child.getAccountNumber());
                assertEquals("Alex", child.getFirstName());
                assertEquals("Jones", child.getLastName());
                assertEquals(LocalDate.parse("2026-01-21"), child.getDateImposed());
                assertEquals("Child Court", child.getImposedBy());
                assertNull(child.getReference());
            });
    }

    @Test
    void getConsolidatedAccounts_whenHeaderConfirmsNoChildren_returnsEmptyPayloadWithHeaderVersion() {
        stubConsolidatedError("-20013");
        BigInteger version = new BigInteger("123456789012345678901234567890");
        stubHeader(LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                       .hasConsolidatedAccounts(false).version(version).build());

        GetDefendantAccountConsolidatedAccountsResult response =
            legacyDefendantAccountService.getConsolidatedAccounts(233300L);

        assertEquals(List.of(), response.getPayload());
        assertEquals(version, response.getVersion());
        verifyNoInteractions(legacyConsolidatedAccountMapper);
    }

    @ParameterizedTest
    @CsvSource(value = {"true,9", "null,9", "false,null"}, nullValues = "null")
    void getConsolidatedAccounts_whenHeaderDoesNotConfirmVersionedEmptyAccount_preservesError(
        Boolean hasChildren, Long version) {
        stubConsolidatedError("-20013");
        stubHeader(LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                       .hasConsolidatedAccounts(hasChildren)
                       .version(version == null ? null : BigInteger.valueOf(version)).build());

        HttpServerErrorException exception = assertThrows(HttpServerErrorException.class,
            () -> legacyDefendantAccountService.getConsolidatedAccounts(233300L));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verifyNoInteractions(legacyConsolidatedAccountMapper);
    }

    @Test
    void getConsolidatedAccounts_whenHeaderAlsoReportsMissingAccount_returnsNotFound() {
        stubConsolidatedError("-20013");
        stubHeader(LegacyGetDefendantAccountHeaderSummaryResponse.builder()
                       .errorResponse(ErrorResponse.builder().errorCode("-20013").build()).build());

        DefendantAccountNotFoundException exception = assertThrows(DefendantAccountNotFoundException.class,
            () -> legacyDefendantAccountService.getConsolidatedAccounts(233300L));

        assertEquals(233300L, exception.getDefendantAccountId());
    }

    @Test
    void getConsolidatedAccounts_whenOtherLegacyError_doesNotRequestHeader() {
        stubConsolidatedError("-6502");

        assertThrows(HttpServerErrorException.class,
            () -> legacyDefendantAccountService.getConsolidatedAccounts(233300L));

        verify(gatewayService).postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull());
        verifyNoMoreInteractions(gatewayService);
    }

    @Test
    void getConsolidatedAccounts_whenHeaderFails_preservesFailure() {
        stubConsolidatedError("-20013");
        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_HEADER_SUMMARY),
            eq(LegacyGetDefendantAccountHeaderSummaryResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.SERVICE_UNAVAILABLE, null, null, null));

        HttpServerErrorException exception = assertThrows(HttpServerErrorException.class,
            () -> legacyDefendantAccountService.getConsolidatedAccounts(233300L));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
    }

    @Test
    void getConsolidatedAccounts_whenGatewayUnavailable_doesNotUseEmptyAccountFallback() {
        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.SERVICE_UNAVAILABLE,
            LegacyGetDefendantAccountConsolidatedAccountsResponse.builder()
                .errorResponse(ErrorResponse.builder().errorCode("-20013").build()).build(), null, null));

        HttpServerErrorException exception = assertThrows(HttpServerErrorException.class,
            () -> legacyDefendantAccountService.getConsolidatedAccounts(233300L));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
        verify(gatewayService).postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull());
        verifyNoMoreInteractions(gatewayService);
    }

    private void stubConsolidatedError(String errorCode) {
        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_CONSOLIDATED_ACCOUNTS),
            eq(LegacyGetDefendantAccountConsolidatedAccountsResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK,
            LegacyGetDefendantAccountConsolidatedAccountsResponse.builder()
                .errorResponse(ErrorResponse.builder().errorCode(errorCode).build()).build(), null, null));
    }

    private void stubHeader(LegacyGetDefendantAccountHeaderSummaryResponse header) {
        when(gatewayService.postToGateway(
            eq(LegacyDefendantAccountService.GET_HEADER_SUMMARY),
            eq(LegacyGetDefendantAccountHeaderSummaryResponse.class),
            eq(LegacyGetDefendantAccountRequest.builder().defendantAccountId("233300").build()), isNull()
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, header, null, null));
    }

    private GetDefendantAccountConsolidatedAccountsResult mappedResponse(Long version) {
        return GetDefendantAccountConsolidatedAccountsResult.builder()
            .version(BigInteger.valueOf(version))
            .payload(List.of(ConsolidatedAccountDefendantAccount.builder()
                             .accountId(233301L)
                             .accountNumber("233301C")
                             .build()))
            .build();
    }

    private LegacyConsolidatedAccount legacyAccount(Long accountId, String accountNumber) {
        return LegacyConsolidatedAccount.builder()
            .accountId(accountId)
            .accountNumber(accountNumber)
            .individualName(LegacyConsolidatedAccountIndividualName.builder()
                                .forenames("Alex")
                                .surname("Jones")
                                .build())
            .dateImposed(LocalDate.parse("2026-01-21"))
            .imposedBy("Child Court")
            .reference("CHILD-REF")
            .build();
    }
}
