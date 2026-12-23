package uk.gov.hmcts.opal.service.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService.Response;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.CreditorAccount;
import uk.gov.hmcts.opal.dto.legacy.Defendant;
import uk.gov.hmcts.opal.dto.legacy.GetMinorCreditorAccountHeaderSummaryLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.GetMinorCreditorAccountHeaderSummaryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.GetMinorCreditorAccountHeaderSummaryLegacyResponse.CreditorHeaderLegacy;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountAtAGlanceRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountHistoryRequest;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateMinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyCreditorAccountPaymentDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyMinorCreditorSearchResultsResponse;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.GetMinorCreditorHistory200Response;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountResponseMinorCreditorPayment;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchResultMinorCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountsSearchResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorHistoryItemHistory;
import uk.gov.hmcts.opal.generated.model.MinorCreditorHistoryItemHistory.TypeEnum;
import uk.gov.hmcts.opal.generated.model.MinorCreditorSearchRequest;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.generated.model.PayByBacsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentHoldCommon;
import uk.gov.hmcts.opal.mapper.MinorCreditorMapper;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponseCreditor;
import uk.gov.hmcts.opal.mapper.legacy.MinorCreditorAccountHeaderSummaryResponseLegacyMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyMinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyMinorCreditorHistoryMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyUpdateMinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.request.UpdateMinorCreditorAccountRequestMapper;
import uk.gov.hmcts.opal.mapper.response.MinorCreditorAccountAtAGlanceResponseMapper;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;

@ExtendWith(MockitoExtension.class)
class LegacyMinorCreditorServiceTest {

    private static final String SEARCH_MINOR_CREDITOR_ACCOUNTS = "searchMinorCreditorAccounts";
    private static final String GET_MINOR_CREDITOR_ACCOUNT = "getMinorCreditorAccount";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY = "getMinorCreditorAccountHeaderSummary";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE = "getMinorCreditorAccountAtAGlance";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_HISTORY = "getMinorCreditorAccountHistory";
    private static final BigInteger HISTORY_VERSION = new BigInteger("123456789012345678901234567890");

    @Mock
    private GatewayService gatewayService;

    @Mock
    private MinorCreditorAccountAtAGlanceResponseMapper atAGlanceResponseMapper;

    @Mock
    private MinorCreditorAccountHeaderSummaryResponseLegacyMapper headerSummaryResponseMapper;

    @Mock
    private LegacyMinorCreditorAccountResponseMapper minorCreditorAccountResponseMapper;

    @Mock
    private CreditorAccountRepository creditorAccountRepository;

    @Mock
    private UpdateMinorCreditorAccountRequestMapper updateMinorCreditorAccountRequestMapper;

    @Mock
    private LegacyUpdateMinorCreditorAccountResponseMapper updateMinorCreditorAccountResponseMapper;

    @Mock
    private LegacyBusinessUnitCodeResolver legacyBusinessUnitCodeResolver;

    @Spy
    private final MinorCreditorMapper minorCreditorMapper = Mappers.getMapper(MinorCreditorMapper.class);

    @Mock
    private LegacyMinorCreditorHistoryMapper minorCreditorHistoryMapper;

    @InjectMocks
    private LegacyMinorCreditorService legacyMinorCreditorService;

    @Test
    void getMinorCreditorHistory_shouldCallGatewayAndReturnMappedResponse() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 31),
            List.of("amendment,note")
        );
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .fromDate(LocalDate.of(2026, 1, 1))
                .toDate(LocalDate.of(2026, 1, 31))
                .itemTypes(List.of("Amendment", "Note"))
                .build();
        MinorCreditorHistoryLegacyResponse legacyResponse =
            MinorCreditorHistoryLegacyResponse.builder()
                .historyItems(List.of())
                .build();

        LegacyGetMinorCreditorAccountAtAGlanceResponse glanceEntity =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(101L)
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> glanceResponse =
            new GatewayService.Response<>(HttpStatus.OK, glanceEntity, null, null);

        when(gatewayService.postToGateway(
            eq("getMinorCreditorAccountAtAGlance"),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        )).thenReturn(glanceResponse);

        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);
        final GetMinorCreditorHistoryResponse mappedResponse = GetMinorCreditorHistoryResponse.builder()
            .payload(new GetMinorCreditorHistory200Response().historyItems(List.of()))
            .build();
        stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
            .creditor(CreditorHeaderLegacy.builder().accountVersion(HISTORY_VERSION).build()).build());

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        )).thenReturn(gatewayResponse);
        when(minorCreditorHistoryMapper.toOpal(legacyResponse, HISTORY_VERSION)).thenReturn(mappedResponse);

        // Act
        GetMinorCreditorHistoryResponse result = legacyMinorCreditorService.getMinorCreditorHistory(101L, filters);

        // Assert
        assertSame(mappedResponse, result);
        verify(minorCreditorHistoryMapper).toLegacyRequest(101L, filters);
        verify(gatewayService).postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        );
        verify(minorCreditorHistoryMapper).toOpal(legacyResponse, HISTORY_VERSION);
        verifyNoInteractions(headerSummaryResponseMapper, creditorAccountRepository, legacyBusinessUnitCodeResolver);
    }

    @Test
    void getMinorCreditorHistory_shouldCallGatewayWithAllTypesWhenNoFilterIsProvided() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 31),
            null
        );
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .fromDate(LocalDate.of(2026, 1, 1))
                .toDate(LocalDate.of(2026, 1, 31))
                .itemTypes(List.of("Amendment", "Financial", "Note"))
                .build();
        MinorCreditorHistoryLegacyResponse legacyResponse =
            MinorCreditorHistoryLegacyResponse.builder()
                .historyItems(List.of())
                .build();

        LegacyGetMinorCreditorAccountAtAGlanceResponse glanceEntity =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(101L)
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> glanceResponse =
            new GatewayService.Response<>(HttpStatus.OK, glanceEntity, null, null);

        when(gatewayService.postToGateway(
            eq("getMinorCreditorAccountAtAGlance"),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        )).thenReturn(glanceResponse);

        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);
        final GetMinorCreditorHistoryResponse mappedResponse = GetMinorCreditorHistoryResponse.builder()
            .payload(new GetMinorCreditorHistory200Response().historyItems(List.of(
                MinorCreditorHistoryItemHistory.builder().type(TypeEnum.AMENDMENT).build(),
                MinorCreditorHistoryItemHistory.builder().type(TypeEnum.FINANCIAL).build(),
                MinorCreditorHistoryItemHistory.builder().type(TypeEnum.NOTE).build())))
            .build();
        stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
            .creditor(CreditorHeaderLegacy.builder().accountVersion(BigInteger.ONE).build()).build());

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        )).thenReturn(gatewayResponse);
        when(minorCreditorHistoryMapper.toOpal(legacyResponse, BigInteger.ONE)).thenReturn(mappedResponse);

        // Act
        GetMinorCreditorHistoryResponse result = legacyMinorCreditorService.getMinorCreditorHistory(101L, filters);

        // Assert
        assertSame(mappedResponse, result);
        verify(minorCreditorHistoryMapper).toLegacyRequest(101L, filters);
        verify(gatewayService).postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        );
        verify(minorCreditorHistoryMapper).toOpal(legacyResponse, BigInteger.ONE);
    }

    @Test
    void getMinorCreditorHistory_shouldHandleGatewayException() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .build();
        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(
                HttpStatus.INTERNAL_SERVER_ERROR,
                null,
                null,
                new RuntimeException("Gateway error")
            );

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        )).thenReturn(gatewayResponse);

        // Act
        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getMinorCreditorHistory(101L, filters)
        );

        // Assert
        assertEquals("500 Gateway error", exception.getMessage());
        verify(minorCreditorHistoryMapper).toLegacyRequest(101L, filters);
        verify(minorCreditorHistoryMapper, never()).toOpal(any(), any());
        verify(gatewayService, never()).postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class), any(), any());
        verify(minorCreditorHistoryMapper, never()).toOpal(any(), any());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
    }

    @Test
    void getMinorCreditorHistory_shouldHandleLegacyFailure() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .build();
        MinorCreditorHistoryLegacyResponse legacyResponse =
            MinorCreditorHistoryLegacyResponse.builder().historyItems(List.of()).build();
        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(
                HttpStatus.INTERNAL_SERVER_ERROR,
                legacyResponse,
                "<legacy-failure/>",
                null
            );

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        )).thenReturn(gatewayResponse);

        // Act
        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getMinorCreditorHistory(101L, filters)
        );

        // Assert
        assertEquals("500 Legacy gateway returned failure", exception.getMessage());
        verify(minorCreditorHistoryMapper).toLegacyRequest(101L, filters);
        verify(minorCreditorHistoryMapper, never()).toOpal(any(), any());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verify(minorCreditorHistoryMapper, never()).toOpal(any(), any());
        verify(gatewayService, never()).postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class), any(), any());
    }

    @Test
    void getMinorCreditorHistory_shouldDelegateNullLegacyPayload() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .build();
        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, null, null, null);
        final GetMinorCreditorHistoryResponse mappedResponse = GetMinorCreditorHistoryResponse.builder()
            .payload(new GetMinorCreditorHistory200Response().historyItems(List.of()))
            .build();
        stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
            .creditor(CreditorHeaderLegacy.builder().accountVersion(HISTORY_VERSION).build()).build());

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
            MinorCreditorHistoryLegacyResponse.class,
            request,
            null
        )).thenReturn(gatewayResponse);
        when(minorCreditorHistoryMapper.toOpal(null, HISTORY_VERSION)).thenReturn(mappedResponse);

        // Act
        GetMinorCreditorHistoryResponse result = legacyMinorCreditorService.getMinorCreditorHistory(101L, filters);

        // Assert
        assertSame(mappedResponse, result);
        verify(minorCreditorHistoryMapper).toOpal(null, HISTORY_VERSION);
    }

    @Test
    void searchMinorCreditors_shouldMapLegacyResponseToDto() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest
            .builder()
            .businessUnitIds(List.of((short) 1))
            .accountNumber("ACC-1")
            .activeAccountsOnly(true)
            .build();

        Defendant defendant = Defendant.builder()
            .defendantAccountId("5L")
            .firstnames("Jane")
            .surname("Smith")
            .organisation(false)
            .organisationName(null)
            .build();

        CreditorAccount creditorAccount = CreditorAccount.builder()
            .creditorAccountId("2")
            .accountNumber("123456")
            .organisation(true)
            .organisationName("Org Ltd")
            .firstnames("John")
            .surname("Doe")
            .addressLine1("123 Road")
            .postcode("AB12 3CD")
            .businessUnitId("10L")
            .businessUnitName("Unit 10")
            .accountBalance(1000.00)
            .defendant(defendant)
            .build();

        LegacyMinorCreditorSearchResultsResponse legacyResponse = LegacyMinorCreditorSearchResultsResponse.builder()
            .count(1)
            .creditorAccounts(List.of(creditorAccount))
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> response =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(eq(SEARCH_MINOR_CREDITOR_ACCOUNTS),
            eq(LegacyMinorCreditorSearchResultsResponse.class), any(), any()))
            .thenReturn(response);

        MinorCreditorAccountsSearchResponse result = legacyMinorCreditorService.searchMinorCreditors(search);

        assertEquals(1, result.getCount());
        assertEquals(1, result.getCreditorAccounts().size());
        assertEquals("2", result.getCreditorAccounts().getFirst().getCreditorAccountId());
        assertEquals("Jane", result.getCreditorAccounts().getFirst().getDefendant().getFirstnames());

        verify(minorCreditorMapper, times(1)).toCreditor(null);
    }

    @ParameterizedTest
    @MethodSource("minorCreditorAccountIds")
    void searchNormalizesCreditorAccountId(String legacyId, String expectedId) {
        stubSearchResults(CreditorAccount.builder()
            .creditorAccountId(legacyId)
            .build());

        MinorCreditorAccountsSearchResponse result = legacyMinorCreditorService
            .searchMinorCreditors(MinorCreditorSearchRequest.builder().build());

        String actualId = result.getCreditorAccounts().getFirst().getCreditorAccountId();
        assertEquals(expectedId, actualId);
    }

    @Test
    void searchNormalizesMixedResultsWithoutChangingOtherFields() {
        CreditorAccount unprefixed = CreditorAccount.builder()
            .creditorAccountId("730000000123")
            .accountNumber("16000313H")
            .businessUnitId("73")
            .businessUnitName("West London")
            .firstnames("John")
            .surname("Smith")
            .addressLine1("123 Road")
            .accountBalance(12.34)
            .defendant(Defendant.builder().defendantAccountId("730000002175").build())
            .build();

        stubSearchResults(unprefixed,
            CreditorAccount.builder().creditorAccountId("21060000000125").build(),
            CreditorAccount.builder().creditorAccountId("unsupported").build());

        MinorCreditorAccountsSearchResponse result =
            legacyMinorCreditorService.searchMinorCreditors(MinorCreditorSearchRequest.builder().build());

        assertEquals(3, result.getCount());
        assertEquals(List.of("20730000000123", "21060000000125", "unsupported"),
            result.getCreditorAccounts().stream().map(
                MinorCreditorAccountSearchResultMinorCreditor::getCreditorAccountId).toList());

        MinorCreditorAccountSearchResultMinorCreditor account = result.getCreditorAccounts().getFirst();
        assertEquals("16000313H", account.getAccountNumber());
        assertEquals("73", account.getBusinessUnitId());
        assertEquals("West London", account.getBusinessUnitName());
        assertEquals("John", account.getFirstnames());
        assertEquals("Smith", account.getSurname());
        assertEquals("123 Road", account.getAddressLine1());
        assertEquals(new BigDecimal("12.34"), account.getAccountBalance());
        assertEquals("730000002175", account.getDefendant().getDefendantAccountId());
        assertEquals("730000000123", unprefixed.getCreditorAccountId());
    }

    @Test
    void searchResultIdRetrievesSelectedCreditorHeader() {
        stubSearchResults(CreditorAccount.builder()
            .creditorAccountId("730000000123").accountNumber("16000313H").build());

        GetMinorCreditorAccountHeaderSummaryLegacyResponse legacyHeader =
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .creditor(CreditorHeaderLegacy.builder()
                    .accountId("20730000000123")
                    .accountNumber("16000313H")
                    .accountVersion(BigInteger.ONE)
                    .build())
                .build();

        when(gatewayService.postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder()
                .creditorAccountId("20730000000123").build()), any()))
            .thenReturn(new GatewayService.Response<>(HttpStatus.OK, legacyHeader, null, null));

        when(headerSummaryResponseMapper.toOpal(legacyHeader)).thenReturn(
            MinorCreditorAccountHeaderSummaryResponse.builder()
                .creditor(MinorCreditorAccountHeaderSummaryResponseCreditor.builder()
                    .accountId("20730000000123").accountNumber("16000313H").build())
                .build());

        MinorCreditorAccountSearchResultMinorCreditor selected = legacyMinorCreditorService
            .searchMinorCreditors(MinorCreditorSearchRequest.builder().build())
            .getCreditorAccounts().getFirst();

        MinorCreditorAccountHeaderSummaryResponse header = legacyMinorCreditorService
            .getHeaderSummary(Long.valueOf(selected.getCreditorAccountId()));

        assertEquals(selected.getCreditorAccountId(), header.getCreditor().getAccountId());
        assertEquals(selected.getAccountNumber(), header.getCreditor().getAccountNumber());

        verify(gatewayService).postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder()
                .creditorAccountId(selected.getCreditorAccountId()).build()), any());
    }

    @Test
    void searchMinorCreditors_shouldMapLegacyResponseWithCreditorToDto() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest.builder()
            .businessUnitIds(List.of((short) 1))
            .activeAccountsOnly(true)
            .creditor(MinorCreditorAccountSearchCreditor
                .builder()
                .addressLine1("123 Road")
                .postcode("AB12 3CD")
                .organisation(false)
                .organisationName(null)
                .exactMatchOrganisationName(null)
                .surname("Doe")
                .forenames("John")
                .exactMatchSurname(false)
                .exactMatchForenames(false)
                .build())
            .build();

        Defendant defendant = Defendant
            .builder()
            .defendantAccountId("5L")
            .firstnames("Jane")
            .surname("Smith")
            .organisation(false)
            .organisationName(null)
            .build();

        CreditorAccount creditorAccount = CreditorAccount
            .builder()
            .creditorAccountId("2")
            .accountNumber("123456")
            .organisation(true)
            .organisationName("Org Ltd")
            .firstnames("John")
            .surname("Doe")
            .addressLine1("123 Road")
            .postcode("AB12 3CD")
            .businessUnitId("10L")
            .businessUnitName("Unit 10")
            .accountBalance(1000.00)
            .defendant(defendant)
            .build();

        LegacyMinorCreditorSearchResultsResponse legacyResponse = LegacyMinorCreditorSearchResultsResponse.builder()
            .count(1)
            .creditorAccounts(List.of(creditorAccount))
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> response =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(any(), eq(LegacyMinorCreditorSearchResultsResponse.class), any(),
            any())).thenReturn(response);

        MinorCreditorAccountsSearchResponse result = legacyMinorCreditorService.searchMinorCreditors(search);

        assertEquals(1, result.getCount());
        assertEquals(1, result.getCreditorAccounts().size());
        assertEquals("2", result.getCreditorAccounts().getFirst().getCreditorAccountId());
        assertEquals("Jane", result.getCreditorAccounts().getFirst().getDefendant().getFirstnames());

        verify(minorCreditorMapper, times(1)).toCreditor(any(MinorCreditorAccountSearchCreditor.class));
    }

    @Test
    void searchMinorCreditors_shouldMapNullDefendantToNull() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest.builder()
            .businessUnitIds(List.of((short) 1))
            .accountNumber("ACC-2")
            .activeAccountsOnly(true)
            .build();

        CreditorAccount creditorAccount = CreditorAccount.builder()
            .creditorAccountId("3")
            .accountNumber("654321")
            .organisation(true)
            .organisationName("Org Ltd")
            .firstnames("John")
            .surname("Doe")
            .addressLine1("123 Road")
            .postcode("AB12 3CD")
            .businessUnitId("10L")
            .businessUnitName("Unit 10")
            .accountBalance(1000.00)
            .defendant(null)
            .build();

        LegacyMinorCreditorSearchResultsResponse legacyResponse = LegacyMinorCreditorSearchResultsResponse.builder()
            .count(1)
            .creditorAccounts(List.of(creditorAccount))
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> response =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(
            eq(SEARCH_MINOR_CREDITOR_ACCOUNTS),
            eq(LegacyMinorCreditorSearchResultsResponse.class),
            any(),
            any())
        ).thenReturn(response);

        MinorCreditorAccountsSearchResponse result = legacyMinorCreditorService.searchMinorCreditors(search);

        assertEquals(1, result.getCount());
        assertNull(result.getCreditorAccounts().getFirst().getDefendant());

        verify(minorCreditorMapper, times(1)).toCreditor(null);
    }

    @Test
    void searchMinorCreditors_shouldHandleGatewayException() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest.builder()
            .activeAccountsOnly(true)
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> responseWithException =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR,
                null, null, new RuntimeException("Gateway error"));

        when(gatewayService.postToGateway(any(), eq(LegacyMinorCreditorSearchResultsResponse.class), any(), any()))
            .thenReturn(responseWithException);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.searchMinorCreditors(search)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verify(minorCreditorMapper, never()).toCreditor(any(MinorCreditorAccountSearchCreditor.class));
    }

    @Test
    void searchMinorCreditors_shouldHandleLegacyFailure() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest.builder()
            .activeAccountsOnly(true)
            .build();

        LegacyMinorCreditorSearchResultsResponse legacyResponse = LegacyMinorCreditorSearchResultsResponse.builder()
            .creditorAccounts(List.of())
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> response =
            new GatewayService.Response<>(HttpStatus.BAD_REQUEST, legacyResponse, null, null);

        when(gatewayService.postToGateway(any(), eq(LegacyMinorCreditorSearchResultsResponse.class), any(), any()))
            .thenReturn(response);

        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> legacyMinorCreditorService.searchMinorCreditors(search)
        );

        verify(minorCreditorMapper, never())
            .toCreditor(any(MinorCreditorAccountSearchCreditor.class));
    }

    @Test
    void searchMinorCreditors_shouldThrowOnLegacyFailureEntity() {
        MinorCreditorSearchRequest search = MinorCreditorSearchRequest.builder()
            .activeAccountsOnly(true)
            .build();

        LegacyMinorCreditorSearchResultsResponse legacyResponse = LegacyMinorCreditorSearchResultsResponse.builder()
            .count(0)
            .creditorAccounts(List.of())
            .build();

        GatewayService.Response<LegacyMinorCreditorSearchResultsResponse> response =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR, legacyResponse, "legacy failure", null);

        when(gatewayService.postToGateway(
            any(),
            eq(LegacyMinorCreditorSearchResultsResponse.class),
            any(),
            any())
        ).thenReturn(response);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.searchMinorCreditors(search)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verify(minorCreditorMapper, never()).toCreditor(any(MinorCreditorAccountSearchCreditor.class));
    }

    @Test
    void getMinorCreditorAtAGlance_shouldCallResponseMapper() {
        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(66L)
                .creditorAccountVersion(BigInteger.valueOf(1))
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            eq(LegacyGetMinorCreditorAccountAtAGlanceRequest.builder().creditorAccountId("101").build()),
            any())
        ).thenReturn(gatewayResponse);

        MinorCreditorAccountAtAGlanceResponse mapperResponse = MinorCreditorAccountAtAGlanceResponse.builder()
            .creditorAccountId(66L)
            .build();

        when(atAGlanceResponseMapper.toDto(legacyResponse)).thenReturn(mapperResponse);

        MinorCreditorAccountAtAGlanceResponse result = legacyMinorCreditorService
            .getMinorCreditorAtAGlance(101L);

        assertEquals(66L, result.getCreditorAccountId());
    }

    @Test
    void getMinorCreditorAtAGlance_shouldHandleGatewayException() {
        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(66L)
                .creditorAccountVersion(BigInteger.valueOf(1))
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> responseWithException =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR,
                legacyResponse, null, new RuntimeException("Gateway error"));

        when(gatewayService.postToGateway(any(), eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(), any())).thenReturn(responseWithException);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getMinorCreditorAtAGlance(101L)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());

        verify(gatewayService, times(1)).postToGateway(
            any(),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(),
            any()
        );
        verifyNoInteractions(atAGlanceResponseMapper);
    }

    @Test
    void getMinorCreditorAtAGlance_shouldHandleLegacyFailure() {
        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(66L)
                .creditorAccountVersion(BigInteger.valueOf(1))
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> responseWithFailure =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR,
                legacyResponse, null, null);

        when(gatewayService.postToGateway(any(), eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(), any())).thenReturn(responseWithFailure);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getMinorCreditorAtAGlance(101L)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verifyNoInteractions(atAGlanceResponseMapper);

        verify(gatewayService, times(1)).postToGateway(
            any(),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(),
            any()
        );
    }

    @Test
    void getMinorCreditorAccount_shouldMapLegacyResponseToDto() {
        LegacyGetMinorCreditorAccountResponse legacyResponse = LegacyGetMinorCreditorAccountResponse.builder()
            .creditorAccountId(101L)
            .accountVersion(BigInteger.valueOf(7L))
            .partyDetails(LegacyPartyDetails.builder().build())
            .payment(LegacyCreditorAccountPaymentDetails.builder().payByBacs(true).holdPayment(false).build())
            .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();
        mappedResponse.setCreditorAccountId(101L);

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("101").build()),
            any()
        )).thenReturn(gatewayResponse);
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(legacyResponse))
            .thenReturn(mappedResponse);
        when(creditorAccountRepository.findById(101L)).thenReturn(
            Optional.of(CreditorAccountEntity.builder().businessUnitId((short) 77).repayment(true).build())
        );

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(), any()
        )).thenReturn(new Response<>(HttpStatus.OK,
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .businessUnit(BusinessUnitSummary.builder().businessUnitId("77").build())
                .build(),
            null, null));

        MinorCreditorAccountResponse result = legacyMinorCreditorService.getMinorCreditorAccount(101L);

        assertEquals(101L, result.getCreditorAccountId());
        assertEquals((short) 77, result.getBusinessUnitId());
        assertEquals(true, result.getRepayment());

        verify(gatewayService).postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class), any(), any());
    }

    @Test
    void getMinorCreditorAccount_whenLegacyBusinessUnitLookupThrows_returnsAccountWithNullBusinessUnit() {
        MinorCreditorAccountResponse mappedResponse = stubAccountForFailedBusinessUnitResolution();

        when(gatewayService.postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class), any(), any())).thenThrow(
                new RuntimeException("Legacy gateway unavailable"));

        MinorCreditorAccountResponse result = legacyMinorCreditorService.getMinorCreditorAccount(101L);

        assertSame(mappedResponse, result);
        assertEquals(101L, result.getCreditorAccountId());
        assertNull(result.getBusinessUnitId());
        assertTrue(result.getRepayment());
    }

    @Test
    void getMinorCreditorAccount_whenLegacyBusinessUnitIsMissing_returnsAccountWithNullBusinessUnit() {
        MinorCreditorAccountResponse mappedResponse = stubAccountForFailedBusinessUnitResolution();

        when(gatewayService.postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class), any(), any())).thenReturn(
                new Response<>(HttpStatus.OK, GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder().build(),
                    null, null));

        MinorCreditorAccountResponse result = legacyMinorCreditorService.getMinorCreditorAccount(101L);

        assertSame(mappedResponse, result);
        assertEquals(101L, result.getCreditorAccountId());
        assertNull(result.getBusinessUnitId());
        assertTrue(result.getRepayment());
    }

    @Test
    void getHeaderSummary_shouldCallResponseMapper() {
        GetMinorCreditorAccountHeaderSummaryLegacyResponse legacyResponse =
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .creditor(CreditorHeaderLegacy.builder().accountVersion(BigInteger.valueOf(1)).build())
                .build();

        GatewayService.Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder().creditorAccountId("101").build()),
            any())
        ).thenReturn(gatewayResponse);

        MinorCreditorAccountHeaderSummaryResponse mapperResponse =
            MinorCreditorAccountHeaderSummaryResponse.builder()
                .creditor(MinorCreditorAccountHeaderSummaryResponseCreditor.builder()
                    .accountId("101")
                    .build())
                .build();

        when(headerSummaryResponseMapper.toOpal(legacyResponse)).thenReturn(mapperResponse);
        when(creditorAccountRepository.findById(101L)).thenReturn(
            Optional.of(CreditorAccountEntity.builder()
                .businessUnitId((short) 80)
                .repayment(true)
                .build()));

        MinorCreditorAccountHeaderSummaryResponse result = legacyMinorCreditorService.getHeaderSummary(101L);

        assertEquals("101", result.getCreditor().getAccountId());
        assertEquals(BigInteger.ONE, result.getVersion());
        assertTrue(result.getRepayment());
    }

    @Test
    void getHeaderSummary_resolvesBusinessUnitCodeFromBusinessUnitId() {
        GetMinorCreditorAccountHeaderSummaryLegacyResponse legacyResponse =
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .creditor(CreditorHeaderLegacy.builder().accountVersion(BigInteger.ONE).build())
                .businessUnit(uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary.builder()
                                  .businessUnitId("77")
                                  .businessUnitCode("77")
                                  .build())
                .build();

        GatewayService.Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);
        MinorCreditorAccountHeaderSummaryResponse mapperResponse =
            MinorCreditorAccountHeaderSummaryResponse.builder()
                .businessUnit(BusinessUnitSummaryCommon.builder().businessUnitId((short) 77).build())
                .creditor(MinorCreditorAccountHeaderSummaryResponseCreditor.builder().build())
                .build();

        when(gatewayService.postToGateway(
            any(),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder().creditorAccountId("101").build()),
            any())
        ).thenReturn(gatewayResponse);
        when(headerSummaryResponseMapper.toOpal(legacyResponse)).thenReturn(mapperResponse);
        when(legacyBusinessUnitCodeResolver.resolve("77", "77")).thenReturn("0046");

        MinorCreditorAccountHeaderSummaryResponse result = legacyMinorCreditorService.getHeaderSummary(101L);

        assertEquals("0046", result.getBusinessUnit().getBusinessUnitCode());
    }

    @Test
    void getHeaderSummary_shouldHandleGatewayException() {
        GetMinorCreditorAccountHeaderSummaryLegacyResponse legacyResponse =
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .creditor(CreditorHeaderLegacy.builder().accountVersion(BigInteger.valueOf(1)).build())
                .build();

        GatewayService.Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> responseWithException =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR,
                legacyResponse, null, new RuntimeException("Gateway error"));

        when(gatewayService.postToGateway(any(), eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(), any())).thenReturn(responseWithException);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getHeaderSummary(101L)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());

        verify(gatewayService, times(1)).postToGateway(
            any(),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            any()
        );
        verifyNoInteractions(headerSummaryResponseMapper);

        verify(gatewayService, times(1)).postToGateway(
            any(),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            any()
        );
    }

    @Test
    void getHeaderSummary_shouldHandleLegacyFailure() {
        GetMinorCreditorAccountHeaderSummaryLegacyResponse legacyResponse =
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
                .creditor(CreditorHeaderLegacy.builder().accountVersion(BigInteger.valueOf(1)).build())
                .build();

        GatewayService.Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> responseWithFailure =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR,
                legacyResponse, null, null);

        when(gatewayService.postToGateway(any(), eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(), any())).thenReturn(responseWithFailure);

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> legacyMinorCreditorService.getHeaderSummary(101L)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        verifyNoInteractions(headerSummaryResponseMapper);

        verify(gatewayService, times(1)).postToGateway(
            any(),
            eq(GetMinorCreditorAccountHeaderSummaryLegacyResponse.class),
            any(),
            any()
        );
    }

    @Test
    void getMinorCreditorAccount_shouldReturnMappedResponseWhenBusinessUnitNotFound() {
        LegacyGetMinorCreditorAccountResponse legacyResponse = LegacyGetMinorCreditorAccountResponse.builder()
            .creditorAccountId(1L)
            .accountVersion(BigInteger.valueOf(1L))
            .partyDetails(LegacyPartyDetails.builder().build())
            .payment(LegacyCreditorAccountPaymentDetails.builder().payByBacs(true).holdPayment(false).build())
            .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();
        mappedResponse.setCreditorAccountId(1L);

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("1").build()),
            any()
        )).thenReturn(gatewayResponse);
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(legacyResponse))
            .thenReturn(mappedResponse);
        when(creditorAccountRepository.findById(1L)).thenReturn(Optional.empty());

        MinorCreditorAccountResponse result = legacyMinorCreditorService.getMinorCreditorAccount(1L);

        assertEquals(1L, result.getCreditorAccountId());
        assertNull(result.getBusinessUnitId());
        assertEquals(false, result.getRepayment());
    }

    @Test
    void updateMinorCreditorAccount_shouldMapRequestCallGatewayAndReturnMappedResponse() {
        final PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon()
                .partyId("99008")
                .organisationFlag(true)
                .organisationDetails(new OrganisationDetailsCommon().organisationName("Updated Ltd")))
            .address(new AddressDetailsCommon()
                .addressLine1("99 Updated Road")
                .addressLine2("Updated Area")
                .addressLine3("Updated Town")
                .postcode("NW1 1AA"))
            .payment(new CreditorAccountPaymentDetailsCommon()
                .accountName("Updated Account")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("Ref-01"))
            .payByBacs(new PayByBacsCommon().payByBacs(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(true));
        final LegacyUpdateMinorCreditorAccountRequest legacyRequest = LegacyUpdateMinorCreditorAccountRequest.builder()
            .creditorAccountId("1")
            .businessUnitId("77")
            .businessUnitUserId("test.user")
            .accountVersion(BigInteger.valueOf(1))
            .partyDetails(LegacyPartyDetails.builder().partyId("99008").build())
            .address(uk.gov.hmcts.opal.dto.legacy.AddressDetailsLegacy.builder()
                .addressLine1("99 Updated Road")
                .build())
            .payment(LegacyCreditorAccountPaymentDetails.builder()
                .accountName("Updated Account")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("Ref-01")
                .payByBacs(true)
                .holdPayment(true)
                .build())
            .build();
        LegacyUpdateMinorCreditorAccountResponse legacyResponse = LegacyUpdateMinorCreditorAccountResponse.builder()
            .accountVersion(BigInteger.valueOf(2))
            .creditorAccountId(1L)
            .partyDetails(new LegacyPartyDetails())
            .address(new uk.gov.hmcts.opal.dto.legacy.AddressDetailsLegacy())
            .payment(new LegacyCreditorAccountPaymentDetails())
            .build();
        final GatewayService.Response<LegacyUpdateMinorCreditorAccountResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);
        final MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();

        final LegacyGetMinorCreditorAccountResponse existingLegacyResponse =
            LegacyGetMinorCreditorAccountResponse.builder()
            .creditorAccountId(1L)
            .accountVersion(BigInteger.ONE)
            .partyDetails(LegacyPartyDetails.builder().build())
            .payment(LegacyCreditorAccountPaymentDetails.builder().payByBacs(true).holdPayment(false).build())
            .build();
        MinorCreditorAccountResponse existingMappedResponse = new MinorCreditorAccountResponse();
        existingMappedResponse.setPartyDetails(new PartyDetailsCommon().partyId("99008").organisationFlag(true));
        existingMappedResponse.setPayment(new MinorCreditorAccountResponseMinorCreditorPayment()
            .accountName("Existing Account")
            .sortCode("001122")
            .accountNumber("87654321")
            .accountReference("Existing Ref")
            .payByBacs(true));

        GatewayService.Response<LegacyGetMinorCreditorAccountResponse> existingGatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, existingLegacyResponse, null, null);
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("1").build()),
            eq(null)
        )).thenReturn(existingGatewayResponse);
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(existingLegacyResponse))
            .thenReturn(existingMappedResponse);

        when(updateMinorCreditorAccountRequestMapper.toLegacyUpdateMinorCreditorAccountRequest(
            1L,
            (short) 77,
            "test.user",
            BigInteger.ONE,
            request
        )).thenReturn(legacyRequest);
        when(gatewayService.postToGateway(
            "updateMinorCreditorAccount",
            LegacyUpdateMinorCreditorAccountResponse.class,
            legacyRequest,
            null
        )).thenReturn(gatewayResponse);
        when(updateMinorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(legacyResponse))
            .thenReturn(mappedResponse);

        MinorCreditorAccountResponse result = legacyMinorCreditorService.updateMinorCreditorAccount(
            1L,
            request,
            BigInteger.ONE,
            "test.user",
            "Test User",
            (short) 77
        );

        assertSame(mappedResponse, result);
        verify(updateMinorCreditorAccountRequestMapper).toLegacyUpdateMinorCreditorAccountRequest(
            1L,
            (short) 77,
            "test.user",
            BigInteger.ONE,
            request
        );
        verify(gatewayService).postToGateway(
            "updateMinorCreditorAccount",
            LegacyUpdateMinorCreditorAccountResponse.class,
            legacyRequest,
            null
        );
        verify(updateMinorCreditorAccountResponseMapper).toMinorCreditorAccountResponse(legacyResponse);
    }

    @Test
    void getMinorCreditorAtAGlance_shouldThrowEntityNotFoundForAccountNotFound() {
        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .errorResponse(ErrorResponse.builder()
                    .errorCode("-20013")
                    .errorMessage("Account not found")
                    .build())
                .build();

        GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        )).thenReturn(gatewayResponse);

        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> legacyMinorCreditorService.getMinorCreditorAtAGlance(101L)
        );

        assertEquals("Minor creditor account not found", exception.getMessage());
        verifyNoInteractions(atAGlanceResponseMapper);
    }

    @Test
    void getMinorCreditorHistory_shouldCheckAccountWhenHistoryItemsAreNull() {
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .build();

        MinorCreditorHistoryLegacyResponse historyResponse =
            MinorCreditorHistoryLegacyResponse.builder()
                .historyItems(null)
                .build();

        GatewayService.Response<MinorCreditorHistoryLegacyResponse> historyGatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, historyResponse, null, null);

        LegacyGetMinorCreditorAccountAtAGlanceResponse glanceEntity =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .creditorAccountId(101L)
                .build();

        final GatewayService.Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> glanceGatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, glanceEntity, null, null);

        final GetMinorCreditorHistoryResponse mappedResponse = GetMinorCreditorHistoryResponse.builder()
            .payload(new GetMinorCreditorHistory200Response().historyItems(List.of()))
            .build();
        stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
            .creditor(CreditorHeaderLegacy.builder().accountVersion(HISTORY_VERSION).build()).build());

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_HISTORY),
            eq(MinorCreditorHistoryLegacyResponse.class),
            eq(request),
            isNull()
        )).thenReturn(historyGatewayResponse);
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        )).thenReturn(glanceGatewayResponse);
        when(minorCreditorHistoryMapper.toOpal(historyResponse, HISTORY_VERSION)).thenReturn(mappedResponse);

        GetMinorCreditorHistoryResponse result =
            legacyMinorCreditorService.getMinorCreditorHistory(101L, filters);

        assertSame(mappedResponse, result);
        verify(gatewayService).postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        );
        verify(minorCreditorHistoryMapper).toOpal(historyResponse, HISTORY_VERSION);
    }

    @Test
    void getMinorCreditorHistory_shouldNotCheckAccountWhenHistoryIsNotEmpty() {
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);
        LegacyGetMinorCreditorAccountHistoryRequest request =
            LegacyGetMinorCreditorAccountHistoryRequest.builder()
                .creditorAccountId("101")
                .build();

        MinorCreditorHistoryLegacyResponse.LegacyMinorCreditorAccountHistoryItem historyItem =
            MinorCreditorHistoryLegacyResponse.LegacyMinorCreditorAccountHistoryItem.builder()
                .type("Note")
                .build();

        MinorCreditorHistoryLegacyResponse historyResponse =
            MinorCreditorHistoryLegacyResponse.builder()
                .historyItems(List.of(historyItem))
                .build();

        GatewayService.Response<MinorCreditorHistoryLegacyResponse> gatewayResponse =
            new GatewayService.Response<>(HttpStatus.OK, historyResponse, null, null);

        final GetMinorCreditorHistoryResponse mappedResponse = GetMinorCreditorHistoryResponse.builder()
            .payload(new GetMinorCreditorHistory200Response().historyItems(List.of()))
            .build();
        stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse.builder()
            .creditor(CreditorHeaderLegacy.builder().accountVersion(HISTORY_VERSION).build()).build());

        when(minorCreditorHistoryMapper.toLegacyRequest(101L, filters)).thenReturn(request);
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_HISTORY),
            eq(MinorCreditorHistoryLegacyResponse.class),
            eq(request),
            isNull()
        )).thenReturn(gatewayResponse);
        when(minorCreditorHistoryMapper.toOpal(historyResponse, HISTORY_VERSION)).thenReturn(mappedResponse);

        GetMinorCreditorHistoryResponse result =
            legacyMinorCreditorService.getMinorCreditorHistory(101L, filters);

        assertSame(mappedResponse, result);
        verify(minorCreditorHistoryMapper).toOpal(historyResponse, HISTORY_VERSION);
        verify(gatewayService, never()).postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT_AT_A_GLANCE),
            eq(LegacyGetMinorCreditorAccountAtAGlanceResponse.class),
            any(LegacyGetMinorCreditorAccountAtAGlanceRequest.class),
            isNull()
        );
    }

    @Test
    void updateMinorCreditorAccount_whenExistingAccountLookupFails_doesNotCallUpdate() {
        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("1").build()),
            eq(null)
        )).thenReturn(new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR, null, null,
            new RuntimeException("Gateway error")));

        assertThrows(RuntimeException.class, () -> legacyMinorCreditorService.updateMinorCreditorAccount(
            1L, new PatchMinorCreditorAccountRequest(), BigInteger.ONE, "test.user", "Test User", (short) 77));

        verify(gatewayService, never()).postToGateway(
            eq("updateMinorCreditorAccount"),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );
        verify(updateMinorCreditorAccountRequestMapper, never()).toLegacyUpdateMinorCreditorAccountRequest(
            any(), any(), any(), any(), any());
    }

    @Test
    void updateMinorCreditorAccount_whenLookupReturnsNoMappedAccount_doesNotCallUpdate() {
        LegacyGetMinorCreditorAccountResponse existingLegacyResponse =
            LegacyGetMinorCreditorAccountResponse.builder().creditorAccountId(1L).build();

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("1").build()),
            eq(null)
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, existingLegacyResponse, null, null));
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(existingLegacyResponse))
            .thenReturn(null);

        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("99008"))
            .address(new AddressDetailsCommon().addressLine1("99 Updated Road"))
            .payment(new CreditorAccountPaymentDetailsCommon().accountName("New Account"))
            .paymentHold(new PaymentHoldCommon().holdPayment(false));

        assertThrows(IllegalStateException.class, () -> legacyMinorCreditorService.updateMinorCreditorAccount(
            1L, request, BigInteger.ONE, "test.user", "Test User", (short) 77));

        verify(gatewayService, never()).postToGateway(
            eq("updateMinorCreditorAccount"),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        );
        verify(updateMinorCreditorAccountRequestMapper, never()).toLegacyUpdateMinorCreditorAccountRequest(
            any(), any(), any(), any(), any());
    }

    @Test
    void updateMinorCreditorAccount_paymentOmitted_preservesExistingPaymentAndUpdatesHold() {
        PatchMinorCreditorAccountRequest request = patchRequestWithoutPayment()
            .paymentHold(new PaymentHoldCommon().holdPayment(false));

        updateLegacyAccountWithExistingPayment(request);

        assertExistingPayment(request);
        assertEquals(false, request.getPaymentHold().getHoldPayment());
    }

    @Test
    void updateMinorCreditorAccount_paymentHoldOmitted_preservesExistingHoldAndUpdatesPayment() {
        CreditorAccountPaymentDetailsCommon payment = new CreditorAccountPaymentDetailsCommon()
            .accountName("New Account")
            .sortCode("654321")
            .accountNumber("87654321")
            .accountReference("New Ref");
        PatchMinorCreditorAccountRequest request = patchRequestWithoutPayment()
            .payment(payment)
            .payByBacs(new PayByBacsCommon().payByBacs(false));

        updateLegacyAccountWithExistingPayment(request);

        assertSame(payment, request.getPayment());
        assertEquals("New Account", request.getPayment().getAccountName());
        assertEquals(true, request.getPaymentHold().getHoldPayment());
    }

    @Test
    void updateMinorCreditorAccount_partyAddressPaymentAndHoldOmitted_preservesExistingValues() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest();

        updateLegacyAccountWithExistingPayment(request);

        assertEquals("99008", request.getPartyDetails().getPartyId());
        assertEquals("99 Existing Road", request.getAddress().getAddressLine1());
        assertExistingPayment(request);
        assertEquals(true, request.getPaymentHold().getHoldPayment());
    }

    private PatchMinorCreditorAccountRequest patchRequestWithoutPayment() {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("99008").organisationFlag(true))
            .address(new AddressDetailsCommon().addressLine1("99 Updated Road"));
    }

    private void updateLegacyAccountWithExistingPayment(PatchMinorCreditorAccountRequest request) {
        final LegacyGetMinorCreditorAccountResponse existingLegacyResponse =
            LegacyGetMinorCreditorAccountResponse.builder()
            .creditorAccountId(1L)
            .accountVersion(BigInteger.ONE)
            .partyDetails(LegacyPartyDetails.builder().build())
            .payment(LegacyCreditorAccountPaymentDetails.builder()
                .accountName("Existing Account")
                .sortCode("001122")
                .accountNumber("87654321")
                .accountReference("Existing Ref")
                .payByBacs(true)
                .holdPayment(true)
                .build())
            .build();
        MinorCreditorAccountResponse existingMappedResponse = new MinorCreditorAccountResponse();
        existingMappedResponse.setPartyDetails(new PartyDetailsCommon().partyId("99008").organisationFlag(true));
        existingMappedResponse.setAddress(new AddressDetailsCommon().addressLine1("99 Existing Road"));
        existingMappedResponse.setPayment(new MinorCreditorAccountResponseMinorCreditorPayment()
            .accountName("Existing Account")
            .sortCode("001122")
            .accountNumber("87654321")
            .accountReference("Existing Ref")
            .payByBacs(true)
            .holdPayment(true));
        LegacyUpdateMinorCreditorAccountResponse updateLegacyResponse = LegacyUpdateMinorCreditorAccountResponse
            .builder().build();

        when(gatewayService.postToGateway(
            eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class),
            eq(LegacyGetMinorCreditorAccountRequest.builder().accountId("1").build()),
            eq(null)
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, existingLegacyResponse, null, null));
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(existingLegacyResponse))
            .thenReturn(existingMappedResponse);
        when(updateMinorCreditorAccountRequestMapper.toLegacyUpdateMinorCreditorAccountRequest(
            any(), any(), any(), any(), any()
        )).thenReturn(LegacyUpdateMinorCreditorAccountRequest.builder().build());
        when(gatewayService.postToGateway(
            eq("updateMinorCreditorAccount"),
            eq(LegacyUpdateMinorCreditorAccountResponse.class),
            any(),
            eq(null)
        )).thenReturn(new GatewayService.Response<>(HttpStatus.OK, updateLegacyResponse, null, null));
        when(updateMinorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(updateLegacyResponse))
            .thenReturn(new MinorCreditorAccountResponse());

        legacyMinorCreditorService.updateMinorCreditorAccount(
            1L, request, BigInteger.ONE, "test.user", "Test User", (short) 77);
    }

    private void assertExistingPayment(PatchMinorCreditorAccountRequest request) {
        assertEquals("Existing Account", request.getPayment().getAccountName());
        assertEquals("001122", request.getPayment().getSortCode());
        assertEquals("87654321", request.getPayment().getAccountNumber());
        assertEquals("Existing Ref", request.getPayment().getAccountReference());
        assertEquals(true, request.getPayByBacs().getPayByBacs());
    }

    private void stubHistoryHeaderSummary(GetMinorCreditorAccountHeaderSummaryLegacyResponse header) {
        when(gatewayService.postToGateway(GET_MINOR_CREDITOR_ACCOUNT_HEADER_SUMMARY,
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.class,
            GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder().creditorAccountId("101").build(),
            null)).thenReturn(new Response<>(HttpStatus.OK, header, null, null));
    }

    private void stubSearchResults(CreditorAccount... accounts) {
        LegacyMinorCreditorSearchResultsResponse legacy =
            LegacyMinorCreditorSearchResultsResponse.builder().count(accounts.length)
                .creditorAccounts(List.of(accounts)).build();

        when(gatewayService.postToGateway(eq(SEARCH_MINOR_CREDITOR_ACCOUNTS),
            eq(LegacyMinorCreditorSearchResultsResponse.class), any(), any())).thenReturn(
                new GatewayService.Response<>(HttpStatus.OK, legacy, null, null));
    }

    private static Stream<Arguments> minorCreditorAccountIds() {
        return Stream.of(Arguments.of("730000000123", "20730000000123"),
            Arguments.of("1060000000125", "21060000000125"),
            Arguments.of("10000000123", "20010000000123"),
            Arguments.of("230000000123", "20230000000123"),
            Arguments.of("0730000000123", "20730000000123"),
            Arguments.of("20730000000123", "20730000000123"),
            Arguments.of("21060000000125", "21060000000125"),
            Arguments.of(null, null),
            Arguments.of("", ""),
            Arguments.of("   ", "   "),
            Arguments.of("73000000012A", "73000000012A"),
            Arguments.of(" 730000000123", " 730000000123"),
            Arguments.of("730000000123 ", "730000000123 "),
            Arguments.of("0000000123", "0000000123"),
            Arguments.of("30730000000123", "30730000000123"),
            Arguments.of("207300000001234", "207300000001234"));
    }

    private MinorCreditorAccountResponse stubAccountForFailedBusinessUnitResolution() {
        LegacyGetMinorCreditorAccountResponse legacyResponse =
            LegacyGetMinorCreditorAccountResponse.builder().creditorAccountId(101L).build();

        MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();
        mappedResponse.setCreditorAccountId(101L);

        when(gatewayService.postToGateway(eq(GET_MINOR_CREDITOR_ACCOUNT),
            eq(LegacyGetMinorCreditorAccountResponse.class), any(), any())).thenReturn(
                new Response<>(HttpStatus.OK, legacyResponse, null, null));

        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(legacyResponse)).thenReturn(
            mappedResponse);

        when(creditorAccountRepository.findById(101L)).thenReturn(
            Optional.of(CreditorAccountEntity.builder().businessUnitId((short) 10).repayment(true).build()));

        return mappedResponse;
    }
}
