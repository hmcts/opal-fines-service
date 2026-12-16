package uk.gov.hmcts.opal.service.legacy;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.util.VersionUtils.extractBigInteger;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mapstruct.factory.Mappers;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.dto.AddPaymentCardRequestResponse;
import uk.gov.hmcts.opal.dto.PostedDetails;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentCardLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentCardLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentTermsLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentTermsLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTerms;
import uk.gov.hmcts.opal.dto.legacy.LegacyPostedDetails;
import uk.gov.hmcts.opal.exception.UnprocessableException;
import uk.gov.hmcts.opal.generated.model.AddPaymentTermsRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.DefendantAccountPaymentTermsCommonStrict;
import uk.gov.hmcts.opal.generated.model.DefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.generated.model.DefendantAccountPostedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPostedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.GetPaymentTermsResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.InstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.InstalmentPeriodCommonStrict.InstalmentPeriodCodeEnum;
import uk.gov.hmcts.opal.generated.model.PaymentTermsDefendantAccount;
import uk.gov.hmcts.opal.generated.model.PaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.generated.model.PaymentTermsTypeCommonStrict.PaymentTermsTypeCodeEnum;
import uk.gov.hmcts.opal.mapper.legacy.DefendantAccountPaymentTermsLegacyResponseMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyPaymentTermsMapper;
import uk.gov.hmcts.opal.service.opal.DefendantAccountControlValidator;
import uk.gov.hmcts.opal.util.FeatureFlags;

@ExtendWith(MockitoExtension.class)
class LegacyDefendantAccountPaymentTermsServiceTest {

    @Mock
    private GatewayService gatewayService;

    @Mock
    private LegacyDefendantAccountService legacyDefendantAccountService;

    @Spy
    private DefendantAccountControlValidator defendantAccountControlValidator = new DefendantAccountControlValidator();

    @Mock
    private FeatureToggleApi featureToggleApi;

    @Spy
    private LegacyPaymentTermsMapper legacyPaymentTermsMapper = Mappers.getMapper(LegacyPaymentTermsMapper.class);

    @Spy
    private DefendantAccountPaymentTermsLegacyResponseMapper defendantAccountPaymentTermsLegacyResponseMapper =
        Mappers.getMapper(DefendantAccountPaymentTermsLegacyResponseMapper.class);

    @InjectMocks
    private LegacyDefendantAccountPaymentTermsService legacyDefendantAccountPaymentTermsService;

    @Test
    void addPaymentCardRequest_legacy_happyPath() {

        // Given
        AddPaymentCardLegacyResponse legacyResp =
            AddPaymentCardLegacyResponse.builder()
                .defendantAccountId("123")
                .version(BigInteger.valueOf(4))
                .build();

        GatewayService.Response<AddPaymentCardLegacyResponse> gwResp =
            new GatewayService.Response<>(HttpStatus.OK, legacyResp, null, null);

        doReturn(gwResp).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class),
            any(AddPaymentCardLegacyRequest.class),
            isNull()
        );

        // When
        AddPaymentCardRequestResponse out =
            legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L,
                (short) 78, "L080JG", "Tester Name", "4");

        // Then
        assertNotNull(out);
        assertEquals(123L, out.getDefendantAccountId());
    }

    @Test
    void addPaymentCardRequest_legacy_buildsCorrectRequest() {

        // Given
        GatewayService.Response<AddPaymentCardLegacyResponse> gwResp =
            new GatewayService.Response<>(HttpStatus.OK,
                AddPaymentCardLegacyResponse.builder().defendantAccountId("123").version(BigInteger.valueOf(4)).build(),
                null, null);

        ArgumentCaptor<AddPaymentCardLegacyRequest> captor =
            ArgumentCaptor.forClass(AddPaymentCardLegacyRequest.class);

        doReturn(gwResp).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class),
            captor.capture(),
            isNull()
        );

        // When
        legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L, (short) 78,
            "L080JG", "Tester Name", "9");

        // Then
        AddPaymentCardLegacyRequest sent = captor.getValue();
        assertEquals("123", sent.getDefendantAccountId());
        assertEquals("78", sent.getBusinessUnitId());
        assertEquals(BigInteger.valueOf(9), sent.getVersion());
        assertEquals("L080JG", sent.getBusinessUnitUserId());
    }

    @Test
    void addPaymentCardRequest_whenBalanceCheckEnabledAndNegative_preservesVersionAndSubmitsRequest() {
        GatewayService.Response<AddPaymentCardLegacyResponse> response = new GatewayService.Response<>(HttpStatus.OK,
            AddPaymentCardLegacyResponse.builder().defendantAccountId("123").build(), null, null);
        ArgumentCaptor<AddPaymentCardLegacyRequest> requestCaptor =
            ArgumentCaptor.forClass(AddPaymentCardLegacyRequest.class);

        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1B_1_1, FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false)).thenReturn(true);
        when(legacyDefendantAccountService.getAccountBalanceForPaymentCardRequest(123L))
            .thenReturn(new BigDecimal("-1.00"));
        doReturn(response).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), requestCaptor.capture(), isNull());

        legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L, (short) 78,
            "L080JG", "Tester Name", "9");

        InOrder ordered = inOrder(legacyDefendantAccountService, gatewayService);
        ordered.verify(legacyDefendantAccountService).getAccountBalanceForPaymentCardRequest(123L);
        ordered.verify(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(AddPaymentCardLegacyRequest.class), isNull());
        assertEquals(BigInteger.valueOf(9), requestCaptor.getValue().getVersion());
        assertEquals("123", requestCaptor.getValue().getDefendantAccountId());
        assertEquals("78", requestCaptor.getValue().getBusinessUnitId());
        assertEquals("L080JG", requestCaptor.getValue().getBusinessUnitUserId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "0.01"})
    void addPaymentCardRequest_whenBalanceCheckEnabledAndBalanceNotNegative_rejectsRequest(String value) {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1B_1_1, FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false)).thenReturn(true);
        when(legacyDefendantAccountService.getAccountBalanceForPaymentCardRequest(123L))
            .thenReturn(new BigDecimal(value));

        UnprocessableException exception = assertThrows(UnprocessableException.class,
            () -> legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L, (short) 78,
                "L080JG", "Tester Name", "9"));
        assertEquals("Defendant account update blocked: Zero balance check failed because account_balance is "
            + value + ".", exception.getDetailedReason());

        verify(gatewayService, never()).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(), isNull());
    }

    @Test
    void addPaymentCardRequest_whenBalanceLookupFails_doesNotSubmitRequest() {
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1B_1_1, FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false)).thenReturn(true);
        when(legacyDefendantAccountService.getAccountBalanceForPaymentCardRequest(123L))
            .thenThrow(new IllegalStateException("Invalid account balance"));

        assertThrows(IllegalStateException.class,
            () -> legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L, (short) 78,
                "L080JG", "Tester Name", "9"));

        verify(gatewayService, never()).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(), isNull());
    }

    @Test
    void addPaymentCardRequest_whenBalanceCheckDisabled_doesNotRetrieveHeaderSummary() {
        GatewayService.Response<AddPaymentCardLegacyResponse> response = new GatewayService.Response<>(HttpStatus.OK,
            AddPaymentCardLegacyResponse.builder().defendantAccountId("123").build(), null, null);
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1B_1_1, FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false)).thenReturn(false);
        doReturn(response).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(), isNull());

        legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(123L, (short) 78,
            "L080JG", "Tester Name", "9");

        verify(legacyDefendantAccountService, never()).getAccountBalanceForPaymentCardRequest(123L);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void addPaymentCardRequest_legacy_missingBusinessUnitUserId_throws403BeforeGateway(String businessUnitUserId) {
        // Arrange

        // Act
        PermissionNotAllowedException ex = assertThrows(
            PermissionNotAllowedException.class,
            () -> legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(
                123L, (short) 78, businessUnitUserId, "Tester Name", "4")
        );

        // Assert
        assertThat(ex.getPermission()).containsExactly(PermissionV2.AMEND_PAYMENT_TERMS);
        assertThat(ex.getBusinessUnitId()).isEqualTo((short) 78);
        verify(gatewayService, never()).postToGateway(any(), any(), any(), any());
    }

    @Test
    void addPaymentCardRequest_legacy_5xxFailureThrows() {

        GatewayService.Response<AddPaymentCardLegacyResponse> gwResp =
            new GatewayService.Response<>(HttpStatus.INTERNAL_SERVER_ERROR, null, "<error/>", null);

        doReturn(gwResp).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class),
            any(),
            isNull()
        );

        assertThrows(RuntimeException.class, () ->
            legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(99L,
                (short) 78, "L080JG", "Tester Name", "1")
        );
    }

    @Test
    void addPaymentCardRequest_legacy_conflictPreserves409() {
        GatewayService.Response<AddPaymentCardLegacyResponse> response =
            new GatewayService.Response<>(HttpStatus.CONFLICT, null, "stale version", null);
        doReturn(response).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(), isNull());

        HttpClientErrorException exception = assertThrows(HttpClientErrorException.class,
            () -> legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(
                99L, (short) 78, "L080JG", "Tester Name", "1"));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void addPaymentCardRequest_legacy_gatewayExceptionThrows() {

        Throwable ex = new RuntimeException("gateway boom");

        GatewayService.Response<AddPaymentCardLegacyResponse> gwResp =
            new GatewayService.Response<>(HttpStatus.BAD_GATEWAY, ex, null);

        doReturn(gwResp).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class),
            any(),
            isNull()
        );

        assertThrows(RuntimeException.class, () ->
            legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(88L,
                (short) 78, "L080JG", "Tester Name", "2")
        );
    }

    @Test
    void addPaymentCardRequest_legacy_unclassifiedGatewayErrorThrows() {
        GatewayService.Response<AddPaymentCardLegacyResponse> response =
            new GatewayService.Response<>(HttpStatus.BAD_REQUEST, null, "<error/>", null);
        doReturn(response).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class), any(), isNull());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
            () -> legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(
                99L, (short) 78, "L080JG", "Tester Name", "1"));

        assertEquals("Legacy gateway error: 400 BAD_REQUEST", exception.getMessage());
    }

    @Test
    void addPaymentCardRequest_legacy_nullEntityThrows() {

        GatewayService.Response<AddPaymentCardLegacyResponse> gwResp =
            new GatewayService.Response<>(HttpStatus.OK, null, null, null);

        doReturn(gwResp).when(gatewayService).postToGateway(
            eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_CARD_REQUEST),
            eq(AddPaymentCardLegacyResponse.class),
            any(),
            isNull()
        );

        assertThrows(RuntimeException.class, () ->
            legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(55L,
                (short) 78, "L080JG", "Tester Name", "3")
        );
    }

    @Test
    void addPaymentCardRequest_legacy_invalidIfMatchThrows() {
        assertThrows(IllegalArgumentException.class, () ->
            legacyDefendantAccountPaymentTermsService.addPaymentCardRequest(
                1L, (short) 78, "L080JG", "Tester Name", "notANumber")
        );
    }

    @Test
    void legacyPaymentTerms_nonNullEnums_areConverted() {

        var legacy = LegacyGetDefendantAccountPaymentTermsResponse.builder()
            .version(BigInteger.valueOf(1L))
            .paymentTerms(
                uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTerms.builder()
                    .paymentTermsType(new uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType(
                        uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType.PaymentTermsTypeCode.B))
                    .instalmentPeriod(new uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod(
                        uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod.InstalmentPeriodCode.W))
                    .build()
            )
            .build();

        doReturn(new GatewayService.Response<>(HttpStatus.OK, legacy, null, null))
            .when(gatewayService).postToGateway(eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class), any(), any());

        DefendantAccountPaymentTermsResponse out =
            legacyDefendantAccountPaymentTermsService.getPaymentTerms(123L);

        assertNotNull(out.getPaymentTerms().getPaymentTermsType());
        assertNotNull(out.getPaymentTerms().getInstalmentPeriod());
    }

    @Test
    void getPaymentTerms_legacyNullResponse_returnsNull() {
        // Simulate gateway returning a Response with null responseEntity
        doReturn(new GatewayService.Response<>(HttpStatus.OK, null, null, null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class),
                any(), any());

        DefendantAccountPaymentTermsResponse resp =
            legacyDefendantAccountPaymentTermsService.getPaymentTerms(100L);

        // When legacy responseEntity is null, the service should return null
        assertNull(resp);
    }

    @Test
    void getPaymentTerms_versionNull_defaultsToOne_and_mapsPostedDetails() {
        // Build a legacy response where the version is null and postedDetails present
        LegacyPostedDetails legacyPosted = new LegacyPostedDetails();
        legacyPosted.setPostedDate(LocalDateTime.of(2025, 2, 14, 9, 10, 11));
        legacyPosted.setPostedBy("u-x");
        legacyPosted.setPostedByName("User X");

        LegacyPaymentTerms legacyTerms = LegacyPaymentTerms.builder()
            .postedDetails(legacyPosted)
            .build();

        LegacyGetDefendantAccountPaymentTermsResponse legacy =
            LegacyGetDefendantAccountPaymentTermsResponse.builder()
                .version(null) // should default to BigInteger.ONE in response
                .paymentTerms(legacyTerms)
                .paymentCardLastRequested(null)
                .lastEnforcement(null)
                .build();

        doReturn(new GatewayService.Response<>(HttpStatus.OK, legacy, null, null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class),
                any(), any());

        DefendantAccountPaymentTermsResponse out =
            legacyDefendantAccountPaymentTermsService.getPaymentTerms(200L);

        assertNotNull(out);
        // version null -> defaults to BigInteger.ONE
        assertEquals(1L, out.getVersion());

        // payment terms mapped and posted details mapped correctly
        DefendantAccountPaymentTermsCommonStrict pt = out.getPaymentTerms();
        assertNotNull(pt);
        DefendantAccountPostedDetailsCommonStrict pd = pt.getPostedDetails().get();
        assertNotNull(pd);
        assertEquals(
            LocalDateTime.of(2025, 2, 14, 9, 10, 11), pd.getPostedDate());
        assertEquals("u-x", pd.getPostedBy().get());
        assertEquals("User X", pd.getPostedByName().get());
    }

    @Test
    void getPaymentTerms_paymentTermsNull_returnsResponseWithNullPaymentTerms() {
        // legacy with the version present but no paymentTerms
        LegacyGetDefendantAccountPaymentTermsResponse legacy =
            LegacyGetDefendantAccountPaymentTermsResponse.builder()
                .version(BigInteger.valueOf(2L))
                .paymentTerms(null)
                .paymentCardLastRequested(LocalDate.parse("2024-01-01"))
                .lastEnforcement("LE-1")
                .build();

        doReturn(new GatewayService.Response<>(HttpStatus.OK, legacy, null, null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class),
                any(), any());

        DefendantAccountPaymentTermsResponse out =
            legacyDefendantAccountPaymentTermsService.getPaymentTerms(300L);

        assertNotNull(out);
        assertEquals(2L, out.getVersion());
        assertNull(out.getPaymentTerms());
        assertEquals(LocalDate.parse("2024-01-01"), out.getPaymentCardLastRequested());
        assertEquals("LE-1", out.getLastEnforcement());
    }

    @Test
    void getPaymentTerms_gatewayException_returnsNullResponse() {
        doReturn(new GatewayService.Response<>(HttpStatus.BAD_GATEWAY,
            new RuntimeException("gateway unavailable"), null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class), any(), any());

        assertNull(legacyDefendantAccountPaymentTermsService.getPaymentTerms(400L));
    }

    @Test
    void getPaymentTerms_plainClientError_returnsNullResponse() {
        doReturn(new GatewayService.Response<>(HttpStatus.BAD_REQUEST, null, "<client-error/>", null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class), any(), any());

        assertNull(legacyDefendantAccountPaymentTermsService.getPaymentTerms(402L));
    }

    @Test
    void getPaymentTerms_legacyFailure_logsAndMapsResponse() {
        LegacyGetDefendantAccountPaymentTermsResponse legacy =
            LegacyGetDefendantAccountPaymentTermsResponse.builder()
                .version(BigInteger.ONE)
                .paymentTerms(LegacyPaymentTerms.builder().build())
                .build();
        doReturn(new GatewayService.Response<>(HttpStatus.SERVICE_UNAVAILABLE, legacy,
            "<legacy-failure/>", null))
            .when(gatewayService).postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.GET_PAYMENT_TERMS),
                eq(LegacyGetDefendantAccountPaymentTermsResponse.class), any(), any());

        DefendantAccountPaymentTermsResponse response =
            legacyDefendantAccountPaymentTermsService.getPaymentTerms(401L);

        assertNotNull(response);
        assertEquals(1L, response.getVersion());
        assertNotNull(response.getPaymentTerms());
    }

    @Test
    void legacyPaymentTermsRequestMappers_coverNullAndUnknownValues() {
        assertNull(legacyDefendantAccountPaymentTermsService.mapLegacyPostedDetails(null));
        assertNull(legacyDefendantAccountPaymentTermsService.mapLegacyPaymentTermsType(null));
        assertNull(legacyDefendantAccountPaymentTermsService.mapLegacyPaymentTermsType(
            PaymentTermsTypeCommonStrict.builder().build()));
        assertNull(legacyDefendantAccountPaymentTermsService.mapLegacyInstalmentPeriod(null));
        assertNull(legacyDefendantAccountPaymentTermsService.mapLegacyInstalmentPeriod(
            InstalmentPeriodCommonStrict.builder().build()));
        assertNull(legacyDefendantAccountPaymentTermsService.mapPaymentTermsTypeCodeEnum(null));
        assertNull(legacyDefendantAccountPaymentTermsService.mapInstalmentPeriodCodeEnum(null));

        assertEquals(uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType.PaymentTermsTypeCode.P,
            legacyDefendantAccountPaymentTermsService.mapPaymentTermsTypeCodeEnum("P"));
        assertEquals(uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType.PaymentTermsTypeCode.I,
            legacyDefendantAccountPaymentTermsService.mapPaymentTermsTypeCodeEnum("I"));
        assertEquals(uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod.InstalmentPeriodCode.M,
            legacyDefendantAccountPaymentTermsService.mapInstalmentPeriodCodeEnum("M"));
        assertEquals(uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod.InstalmentPeriodCode.F,
            legacyDefendantAccountPaymentTermsService.mapInstalmentPeriodCodeEnum("F"));

        assertThrows(IllegalArgumentException.class,
            () -> legacyDefendantAccountPaymentTermsService.mapPaymentTermsTypeCodeEnum("unknown"));
        assertThrows(IllegalArgumentException.class,
            () -> legacyDefendantAccountPaymentTermsService.mapInstalmentPeriodCodeEnum("unknown"));
    }

    @Test
    void toPostedDetails_reflection_nullAndNonNull() throws Exception {
        // Use reflection to call the private static toPostedDetails(LegacyPostedDetails)
        Method m = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toPostedDetails", LegacyPostedDetails.class);
        m.setAccessible(true);

        // null -> null
        Object nullResult = m.invoke(null, (Object) null);
        assertNull(nullResult);

        // non-null -> PostedDetails with fields copied
        LegacyPostedDetails legacyPosted = new LegacyPostedDetails();
        legacyPosted.setPostedDate(
            LocalDateTime.of(2023, 12, 25, 9, 10, 11));
        legacyPosted.setPostedBy("user-99");
        legacyPosted.setPostedByName("Xmas User");

        Object mapped = m.invoke(null, legacyPosted);
        assertNotNull(mapped);

        // mapped is uk.gov.hmcts.opal.dto.PostedDetails
        PostedDetails pd = (PostedDetails) mapped;
        assertEquals(LocalDateTime.of(2023, 12, 25, 9, 10, 11),
            pd.getPostedDate());
        assertEquals("user-99", pd.getPostedBy());
        assertEquals("Xmas User", pd.getPostedByName());
    }

    @Test
    void legacyPaymentTermsResponseMappers_coverNullSources() throws Exception {
        Method toValue = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toValue", JsonNullable.class);
        Method toPaymentTerms = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toPaymentTerms", LegacyPaymentTerms.class);
        Method toPaymentTermsType = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toPaymentTermsType", uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType.class);
        toValue.setAccessible(true);
        toPaymentTerms.setAccessible(true);
        toPaymentTermsType.setAccessible(true);
        Method toInstalmentPeriod = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toInstalmentPeriod", uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod.class);
        toInstalmentPeriod.setAccessible(true);

        assertNull(toValue.invoke(null, (Object) null));
        assertNull(toPaymentTerms.invoke(null, (Object) null));
        assertNull(toPaymentTermsType.invoke(null, (Object) null));
        assertNull(toInstalmentPeriod.invoke(null, (Object) null));
    }

    @Test
    void legacyPaymentTermsResponseMappers_coverNullEnumCodes() throws Exception {
        Method toPaymentTermsType = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toPaymentTermsType", uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType.class);
        Method toInstalmentPeriod = LegacyDefendantAccountPaymentTermsService.class
            .getDeclaredMethod("toInstalmentPeriod", uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod.class);
        toPaymentTermsType.setAccessible(true);
        toInstalmentPeriod.setAccessible(true);

        Object paymentTermsType = toPaymentTermsType.invoke(null,
            new uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType());
        Object instalmentPeriod = toInstalmentPeriod.invoke(null,
            new uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod());

        assertNotNull(paymentTermsType);
        assertNotNull(instalmentPeriod);
    }

    @Test
    void addPaymentTerms_whenGatewayResponseWithSuccess_thenReturnMappedResponse() {
        // Given
        long defendantAccountId = 1L;
        String businessUnitId = "BU";
        String businessUnitUserId = "U";
        String ifMatch = "\"1\"";
        var legacyResponse = createAddPaymentTermsLegacyResponse(defendantAccountId, ifMatch);
        var gateWayResponse = new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);

        // When
        doReturn(gateWayResponse).when(gatewayService).postToGateway(any(), any(), any(), any());

        var actualResponse = legacyDefendantAccountPaymentTermsService.addPaymentTerms(
            defendantAccountId, businessUnitId,
            businessUnitUserId, "Tester Name", ifMatch, null
        );

        // Then
        var requestCaptor = ArgumentCaptor.forClass(AddPaymentTermsLegacyRequest.class);

        verify(gatewayService, times(1))
            .postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_TERMS),
                eq(AddPaymentTermsLegacyResponse.class),
                requestCaptor.capture(),
                isNull()
            );

        assertAddPaymentTermsLegacyRequest(
            requestCaptor.getValue(), defendantAccountId, businessUnitId,
            businessUnitUserId, ifMatch
        );
        assertGetDefendantAccountPaymentTermsResponse(actualResponse, legacyResponse);
    }

    @Test
    void addPaymentTerms_serializesNestedLegacyPayloadInSnakeCase() {
        // Given
        long defendantAccountId = 770000004141L;
        String businessUnitId = "77";
        String businessUnitUserId = "L077JG";
        String ifMatch = "\"835509468493002959816526022013198014020000027212\"";
        var legacyResponse = createAddPaymentTermsLegacyResponse(defendantAccountId, ifMatch);
        var gateWayResponse = new GatewayService.Response<>(HttpStatus.OK, legacyResponse, null, null);
        PaymentTermsDefendantAccount paymentTermsDefendantAccount = PaymentTermsDefendantAccount.builder()
            .extension(true)
            .reasonForExtension("dmweoapde")
            .paymentTermsType(PaymentTermsTypeCommonStrict.builder().paymentTermsTypeCode(PaymentTermsTypeCodeEnum.B)
                .build())
            .effectiveDate(LocalDate.parse("2026-08-09"))
            .instalmentPeriod(InstalmentPeriodCommonStrict.builder().instalmentPeriodCode(InstalmentPeriodCodeEnum.W)
                .build())
            .lumpSumAmount(new BigDecimal("100.00"))
            .postedDetails(EnforcementPostedDetailsCommonStrict.builder()
                .postedBy(businessUnitUserId)
                .postedByName("opal-test")
                .build())
            .build();
        AddPaymentTermsRequestDefendantAccount addPaymentTermsRequest = AddPaymentTermsRequestDefendantAccount.builder()
            .paymentTerms(paymentTermsDefendantAccount)
            .build();

        doReturn(gateWayResponse).when(gatewayService).postToGateway(any(), any(), any(), any());

        // When
        legacyDefendantAccountPaymentTermsService.addPaymentTerms(
            defendantAccountId, businessUnitId, businessUnitUserId, "opal-test", ifMatch, addPaymentTermsRequest
        );

        // Then
        var requestCaptor = ArgumentCaptor.forClass(AddPaymentTermsLegacyRequest.class);

        verify(gatewayService, times(1))
            .postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_TERMS),
                eq(AddPaymentTermsLegacyResponse.class),
                requestCaptor.capture(),
                isNull()
            );

        JsonNode json = ToJsonString.getObjectMapper().readTree(
            ToJsonString.getObjectMapper().writeValueAsString(requestCaptor.getValue())
        );
        JsonNode paymentTerms = json.get("payment_terms");

        assertThat(json.has("defendant_account_id")).isTrue();
        assertThat(json.has("business_unit_id")).isTrue();
        assertThat(json.has("business_unit_user_id")).isTrue();
        assertThat(paymentTerms.get("effective_date").asText()).isEqualTo("2026-08-09");
        assertThat(paymentTerms.get("reason_for_extension").asText()).isEqualTo("dmweoapde");
        assertThat(paymentTerms.get("payment_terms_type").get("payment_terms_type_code").asText()).isEqualTo("B");
        assertThat(paymentTerms.get("instalment_period").get("instalment_period_code").asText()).isEqualTo("W");
        assertThat(paymentTerms.get("posted_details").get("posted_by").asText()).isEqualTo(businessUnitUserId);
        assertThat(paymentTerms.get("posted_details").get("posted_by_name").asText()).isEqualTo("opal-test");

        assertThat(paymentTerms.has("effectiveDate")).isFalse();
        assertThat(paymentTerms.has("reasonForExtension")).isFalse();
        assertThat(paymentTerms.has("paymentTermsType")).isFalse();
        assertThat(paymentTerms.has("instalmentPeriod")).isFalse();
        assertThat(paymentTerms.has("postedDetails")).isFalse();
        assertThat(paymentTerms.get("payment_terms_type").has("paymentTermsTypeCode")).isFalse();
        assertThat(paymentTerms.get("instalment_period").has("instalmentPeriodCode")).isFalse();
        assertThat(paymentTerms.get("posted_details").has("postedBy")).isFalse();
        assertThat(paymentTerms.get("posted_details").has("postedByName")).isFalse();
    }

    private static AddPaymentTermsLegacyResponse createAddPaymentTermsLegacyResponse(long defendantAccountId,
        String ifMatch) {
        return AddPaymentTermsLegacyResponse.builder()
            .defendantAccountId(String.valueOf(defendantAccountId))
            .version(extractBigInteger(ifMatch))
            .paymentTerms(LegacyPaymentTerms.builder().build())
            .paymentCardLastRequested(LocalDate.now().minusWeeks(1))
            .lastEnforcement("12345")
            .build();
    }

    private static void assertAddPaymentTermsLegacyRequest(AddPaymentTermsLegacyRequest legacyRequest,
        long defendantAccountId, String businessUnitId,
        String businessUnitUserId, String ifMatch) {
        assertNotNull(legacyRequest);
        assertThat(legacyRequest.getDefendantAccountId()).isEqualTo(String.valueOf(defendantAccountId));
        assertThat(legacyRequest.getBusinessUnitId()).isEqualTo(businessUnitId);
        assertThat(legacyRequest.getBusinessUnitUserId()).isEqualTo(businessUnitUserId);
        assertThat(legacyRequest.getVersion()).isEqualTo(extractBigInteger(ifMatch));
    }

    private static void assertGetDefendantAccountPaymentTermsResponse(
        GetPaymentTermsResponseDefendantAccount actualResponse, AddPaymentTermsLegacyResponse legacyResponse) {

        assertNotNull(actualResponse);
        assertThat(actualResponse.getVersion()).isEqualTo(legacyResponse.getVersion());
        assertNotNull(actualResponse.getPaymentTerms());
        assertThat(actualResponse.getPaymentCardLastRequested())
            .isEqualTo(JsonNullable.of(legacyResponse.getPaymentCardLastRequested()));
        assertThat(actualResponse.getLastEnforcement())
            .isEqualTo(JsonNullable.of(legacyResponse.getLastEnforcement()));
    }

    @Test
    void addPaymentTerms_whenGatewayResponseWithException_thenDoNotReturnEntity() {
        // Given
        long defendantAccountId = 1L;
        String businessUnitId = "BU";
        String businessUnitUserId = "U";
        String ifMatch = "\"1\"";

        // When
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR))
            .when(gatewayService).postToGateway(
                any(),
                any(),
                any(),
                any()
            );

        // Then
        assertThrows(
            HttpServerErrorException.class, () ->
                legacyDefendantAccountPaymentTermsService.addPaymentTerms(
                    defendantAccountId, businessUnitId,
                    businessUnitUserId, "Tester Name", ifMatch, null
                )
        );

        var requestCaptor = ArgumentCaptor.forClass(AddPaymentTermsLegacyRequest.class);

        verify(gatewayService, times(1))
            .postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_TERMS),
                eq(AddPaymentTermsLegacyResponse.class),
                requestCaptor.capture(),
                isNull()
            );

        assertAddPaymentTermsLegacyRequest(
            requestCaptor.getValue(), defendantAccountId, businessUnitId,
            businessUnitUserId, ifMatch
        );
    }

    @Test
    void addPaymentTerms_whenGatewayResponseWithLegacyFailure_thenStillReturnMappedResponse() {
        // Given
        long defendantAccountId = 1L;
        String businessUnitId = "BU";
        String businessUnitUserId = "U";
        String ifMatch = "\"1\"";

        var legacyResponse = createAddPaymentTermsLegacyResponse(defendantAccountId, ifMatch);
        var gateWayResponse = new GatewayService.Response<>(
            HttpStatus.SERVICE_UNAVAILABLE, legacyResponse,
            "<legacy-failure/>", null
        );

        // When
        doReturn(gateWayResponse).when(gatewayService).postToGateway(any(), any(), any(), any());

        var actualResponse = legacyDefendantAccountPaymentTermsService.addPaymentTerms(
            defendantAccountId, businessUnitId,
            businessUnitUserId, "Tester Name", ifMatch, null
        );

        // Then
        var requestCaptor = ArgumentCaptor.forClass(AddPaymentTermsLegacyRequest.class);

        verify(gatewayService, times(1))
            .postToGateway(
                eq(LegacyDefendantAccountPaymentTermsService.ADD_PAYMENT_TERMS),
                eq(AddPaymentTermsLegacyResponse.class),
                requestCaptor.capture(),
                isNull()
            );

        assertAddPaymentTermsLegacyRequest(
            requestCaptor.getValue(), defendantAccountId, businessUnitId,
            businessUnitUserId, ifMatch
        );
        assertGetDefendantAccountPaymentTermsResponse(actualResponse, legacyResponse);
    }

    @Test
    void addPaymentTerms_whenGatewayResponseContainsException_thenReturnMappedEntity() {
        long defendantAccountId = 2L;
        String ifMatch = "\"2\"";
        AddPaymentTermsLegacyResponse legacyResponse =
            createAddPaymentTermsLegacyResponse(defendantAccountId, ifMatch);
        var gatewayResponse = new GatewayService.Response<>(HttpStatus.BAD_GATEWAY, legacyResponse,
            null, new RuntimeException("gateway unavailable"));
        doReturn(gatewayResponse).when(gatewayService).postToGateway(any(), any(), any(), any());

        GetPaymentTermsResponseDefendantAccount response = legacyDefendantAccountPaymentTermsService.addPaymentTerms(
            defendantAccountId, "BU", "U", "Tester Name", ifMatch, null);

        assertGetDefendantAccountPaymentTermsResponse(response, legacyResponse);
    }
}
