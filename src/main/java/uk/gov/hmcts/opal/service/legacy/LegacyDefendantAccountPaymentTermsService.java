package uk.gov.hmcts.opal.service.legacy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService.Response;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.dto.AddPaymentCardRequestResponse;
import uk.gov.hmcts.opal.dto.PaymentTerms;
import uk.gov.hmcts.opal.dto.PostedDetails;
import uk.gov.hmcts.opal.dto.common.InstalmentPeriod;
import uk.gov.hmcts.opal.dto.common.PaymentTermsType;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentCardLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentCardLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentTermsLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.AddPaymentTermsLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTerms;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType;
import uk.gov.hmcts.opal.dto.legacy.LegacyPostedDetails;
import uk.gov.hmcts.opal.generated.model.AddPaymentTermsRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.DefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.generated.model.EnforcementPostedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.GetPaymentTermsResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.InstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.PaymentTermsDefendantAccount;
import uk.gov.hmcts.opal.generated.model.PaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.mapper.legacy.LegacyPaymentTermsMapper;
import uk.gov.hmcts.opal.mapper.legacy.DefendantAccountPaymentTermsLegacyResponseMapper;
import uk.gov.hmcts.opal.service.iface.DefendantAccountPaymentTermsServiceInterface;
import uk.gov.hmcts.opal.service.opal.DefendantAccountControlValidator;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.gov.hmcts.opal.util.VersionUtils;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.LegacyDefendantAccountPaymentTermsService")
public class LegacyDefendantAccountPaymentTermsService implements DefendantAccountPaymentTermsServiceInterface {

    public static final String ADD_PAYMENT_TERMS = "addDefendantAccountPaymentTerms";
    public static final String GET_PAYMENT_TERMS = "getDefendantAccountPaymentTerms";
    public static final String ADD_PAYMENT_CARD_REQUEST = "addDefendantAccountPaymentCard";

    private final GatewayService gatewayService;
    private final LegacyDefendantAccountService legacyDefendantAccountService;
    private final DefendantAccountControlValidator defendantAccountControlValidator;
    private final FeatureToggleApi featureToggleApi;
    private final LegacyPaymentTermsMapper legacyPaymentTermsMapper;

    private final DefendantAccountPaymentTermsLegacyResponseMapper defendantAccountPaymentTermsLegacyMapper;

    @Override
    public DefendantAccountPaymentTermsResponse getPaymentTerms(Long defendantAccountId) {

        Response<LegacyGetDefendantAccountPaymentTermsResponse> response = gatewayService.postToGateway(
            GET_PAYMENT_TERMS, LegacyGetDefendantAccountPaymentTermsResponse.class,
            createGetDefendantAccountRequest(defendantAccountId.toString()), null);

        if (response.isError()) {
            log.error(":getPaymentTerms: Legacy Gateway response: HTTP Response Code: {}", response.code);
            if (response.isException()) {
                log.error(":getPaymentTerms:", response.exception);
            } else if (response.isLegacyFailure()) {
                log.error(":getPaymentTerms: Legacy Gateway: body: \n{}", response.body);
                LegacyGetDefendantAccountPaymentTermsResponse responseEntity = response.responseEntity;
                log.error(":getPaymentTerms: Legacy Gateway: entity: \n{}", responseEntity.toXml());
            }
        } else if (response.isSuccessful()) {
            log.info(":getPaymentTerms: Legacy Gateway response: Success.");
        }

        return defendantAccountPaymentTermsLegacyMapper.toResponse(response.responseEntity);
    }

    @Override
    public GetPaymentTermsResponseDefendantAccount addPaymentTerms(Long defendantAccountId,
        String businessUnitId,
        String businessUnitUserId,
        String postedByName,
        String ifMatch,
        AddPaymentTermsRequestDefendantAccount paymentTermsRequest) {

        var legacyRequest = createAddPaymentTermsLegacyRequest(defendantAccountId, businessUnitId, businessUnitUserId,
            ifMatch, paymentTermsRequest);

        var response = gatewayService.postToGateway(ADD_PAYMENT_TERMS, AddPaymentTermsLegacyResponse.class,
            legacyRequest, null);

        checkResponseForError(response, "addPaymentTerms");

        return createGetDefendantAccountPaymentTermsResponse(response.responseEntity);
    }

    private static <T> void checkResponseForError(Response<T> response, String method) {
        if (response.isError()) {
            log.error(":{}: legacy error HTTP {}", method, response.code);
            if (response.isException()) {
                log.error(":{}: exception:", method, response.exception);
            } else if (response.isLegacyFailure()) {
                log.error(":{}: legacy failure body:\n{}", method, response.body);
            }
        } else if (response.isSuccessful()) {
            log.info(":{}: legacy success.", method);
        }
    }

    private AddPaymentTermsLegacyRequest createAddPaymentTermsLegacyRequest(Long defendantAccountId,
        String businessUnitId,
        String businessUnitUserId,
        String ifMatch,
        AddPaymentTermsRequestDefendantAccount addPaymentTermsRequest) {

        return AddPaymentTermsLegacyRequest.builder()
            .defendantAccountId(String.valueOf(defendantAccountId))
            .businessUnitId(businessUnitId)
            .businessUnitUserId(businessUnitUserId)
            .version(VersionUtils.extractBigInteger(ifMatch))
            .paymentTerms(mapPaymentTerms(addPaymentTermsRequest == null
                ? null : addPaymentTermsRequest.getPaymentTerms()))
            .requestPaymentCard(addPaymentTermsRequest == null
                ? null : addPaymentTermsRequest.getRequestPaymentCard().orElse(null))
            .generatePaymentTermsChangeLetter(addPaymentTermsRequest != null
                ? addPaymentTermsRequest.getGeneratePaymentTermsChangeLetter().orElse(null) : null)
            .build();
    }

    private LegacyPaymentTerms mapPaymentTerms(PaymentTermsDefendantAccount pt) {
        if (pt == null) {
            return null;
        }

        return LegacyPaymentTerms.builder()
            .daysInDefault(toValue(pt.getDaysInDefault()))
            .dateDaysInDefaultImposed(toValue(pt.getDateDaysInDefaultImposed()))
            .extension(Boolean.TRUE.equals(pt.getExtension()))
            .reasonForExtension(toValue(pt.getReasonForExtension()))
            .paymentTermsType(mapLegacyPaymentTermsType(pt.getPaymentTermsType()))
            .effectiveDate(toValue(pt.getEffectiveDate()))
            .instalmentPeriod(mapLegacyInstalmentPeriod(pt.getInstalmentPeriod().orElse(null)))
            .lumpSumAmount(toValue(pt.getLumpSumAmount()))
            .instalmentAmount(toValue(pt.getInstalmentAmount()))
            .postedDetails(mapLegacyPostedDetails(pt.getPostedDetails().orElse(null)))
            .build();
    }

    private static <T> T toValue(JsonNullable<T> source) {
        return source == null ? null : source.orElse(null);
    }

    LegacyPostedDetails mapLegacyPostedDetails(EnforcementPostedDetailsCommonStrict pd) {
        if (pd == null) {
            return null;
        }
        LegacyPostedDetails lpd = new LegacyPostedDetails();
        lpd.setPostedDate(pd.getPostedDate());
        lpd.setPostedBy(pd.getPostedBy().orElse(null));
        lpd.setPostedByName(pd.getPostedByName().orElse(null));
        return lpd;
    }

    LegacyPaymentTermsType mapLegacyPaymentTermsType(PaymentTermsTypeCommonStrict modern) {
        if (modern == null || modern.getPaymentTermsTypeCode() == null) {
            return null;
        }
        String code = modern.getPaymentTermsTypeCode().getValue();
        LegacyPaymentTermsType lpt = new LegacyPaymentTermsType();
        lpt.setPaymentTermsTypeCode(mapPaymentTermsTypeCodeEnum(code));
        return lpt;
    }

    LegacyInstalmentPeriod mapLegacyInstalmentPeriod(InstalmentPeriodCommonStrict modern) {
        if (modern == null || modern.getInstalmentPeriodCode() == null) {
            return null;
        }
        String code = modern.getInstalmentPeriodCode().getValue();
        LegacyInstalmentPeriod lip = new LegacyInstalmentPeriod();
        lip.setInstalmentPeriodCode(mapInstalmentPeriodCodeEnum(code));
        return lip;
    }

    LegacyPaymentTermsType.PaymentTermsTypeCode mapPaymentTermsTypeCodeEnum(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.toUpperCase()) {
            case "B" -> LegacyPaymentTermsType.PaymentTermsTypeCode.B;
            case "P" -> LegacyPaymentTermsType.PaymentTermsTypeCode.P;
            case "I" -> LegacyPaymentTermsType.PaymentTermsTypeCode.I;
            default -> throw new IllegalArgumentException("Unknown PaymentTermsType code: " + code);
        };
    }

    LegacyInstalmentPeriod.InstalmentPeriodCode mapInstalmentPeriodCodeEnum(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.toUpperCase()) {
            case "W" -> LegacyInstalmentPeriod.InstalmentPeriodCode.W;
            case "M" -> LegacyInstalmentPeriod.InstalmentPeriodCode.M;
            case "F" -> LegacyInstalmentPeriod.InstalmentPeriodCode.F;
            default -> throw new IllegalArgumentException("Unknown InstalmentPeriod code: " + code);
        };
    }

    private GetPaymentTermsResponseDefendantAccount createGetDefendantAccountPaymentTermsResponse(
        AddPaymentTermsLegacyResponse addPaymentTermsResponse) {

        return GetPaymentTermsResponseDefendantAccount.builder()
            .version(Optional.ofNullable(addPaymentTermsResponse.getVersion()).orElse(BigInteger.ONE))
            .paymentTerms(legacyPaymentTermsMapper.toOpal(addPaymentTermsResponse.getPaymentTerms()))
            .paymentCardLastRequested(addPaymentTermsResponse.getPaymentCardLastRequested())
            .lastEnforcement(addPaymentTermsResponse.getLastEnforcement())
            .build();
    }

    /* This is probably common code that will be needed across multiple Legacy requests to get
    Defendant Account details. */
    public static LegacyGetDefendantAccountRequest createGetDefendantAccountRequest(String defendantAccountId) {
        return LegacyGetDefendantAccountRequest.builder()
            .defendantAccountId(defendantAccountId)
            .build();
    }

    private static PaymentTerms toPaymentTerms(LegacyPaymentTerms legacy) {
        if (legacy == null) {
            return null;
        }
        return PaymentTerms.builder()
            .daysInDefault(legacy.getDaysInDefault())
            .dateDaysInDefaultImposed(legacy.getDateDaysInDefaultImposed())
            .extension(legacy.isExtension())
            .reasonForExtension(legacy.getReasonForExtension())
            .paymentTermsType(toPaymentTermsType(legacy.getPaymentTermsType()))
            .effectiveDate(legacy.getEffectiveDate())
            .instalmentPeriod(toInstalmentPeriod(legacy.getInstalmentPeriod()))
            .lumpSumAmount(legacy.getLumpSumAmount())
            .instalmentAmount(legacy.getInstalmentAmount())
            .postedDetails(toPostedDetails(legacy.getPostedDetails()))
            .build();
    }

    private static PaymentTermsType toPaymentTermsType(LegacyPaymentTermsType legacy) {
        if (legacy == null) {
            return null;
        }

        PaymentTermsType.PaymentTermsTypeCode code = null;
        if (legacy.getPaymentTermsTypeCode() != null) {
            code = PaymentTermsType.PaymentTermsTypeCode.fromValue(legacy.getPaymentTermsTypeCode().name());
        }

        return PaymentTermsType.builder()
            .paymentTermsTypeCode(code)
            .build();
    }

    private static InstalmentPeriod toInstalmentPeriod(LegacyInstalmentPeriod legacy) {
        if (legacy == null) {
            return null;
        }

        InstalmentPeriod.InstalmentPeriodCode code = null;
        if (legacy.getInstalmentPeriodCode() != null) {
            code = InstalmentPeriod.InstalmentPeriodCode.fromValue(legacy.getInstalmentPeriodCode().name());
        }

        return InstalmentPeriod.builder()
            .instalmentPeriodCode(code)
            .build();
    }

    private static PostedDetails toPostedDetails(LegacyPostedDetails legacy) {
        if (legacy == null) {
            return null;
        }

        return PostedDetails.builder()
            .postedDate(legacy.getPostedDate())
            .postedBy(legacy.getPostedBy())
            .postedByName(legacy.getPostedByName())
            .build();
    }

    @Override
    public AddPaymentCardRequestResponse addPaymentCardRequest(
        Long defendantAccountId,
        Short businessUnitId,
        String businessUnitUserId,
        String postedByName,
        String ifMatch
    ) {
        log.info(":addPaymentCardRequest (Legacy): accountId={}, bu={}", defendantAccountId, businessUnitId);

        String requiredBusinessUnitUserId = requireBusinessUnitUserId(businessUnitUserId, businessUnitId);
        BigInteger version = VersionUtils.extractBigInteger(ifMatch);

        if (featureToggleApi.isFeatureEnabledWithPropertyValueDefault(FeatureFlags.RELEASE_1B_1_1,
            FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false)) {
            BigDecimal accountBalance = legacyDefendantAccountService
                .getAccountBalanceForPaymentCardRequest(defendantAccountId);
            defendantAccountControlValidator.validatePaymentCardRequestBalance(accountBalance);
        }

        AddPaymentCardLegacyRequest request = buildLegacyRequest(defendantAccountId, businessUnitId,
            requiredBusinessUnitUserId, version);

        AddPaymentCardLegacyResponse response = callGateway(request);
        Long id = Long.valueOf(response.getDefendantAccountId());

        return new AddPaymentCardRequestResponse(id);
    }

    private String requireBusinessUnitUserId(String businessUnitUserId, Short businessUnitId) {
        if (businessUnitUserId == null || businessUnitUserId.isBlank()) {
            throw new PermissionNotAllowedException(
                businessUnitId, PermissionV2.AMEND_PAYMENT_TERMS);
        }
        return businessUnitUserId;
    }

    private AddPaymentCardLegacyRequest buildLegacyRequest(
        Long defendantAccountId,
        Short businessUnitId,
        String businessUnitUserId,
        BigInteger version
    ) {
        return AddPaymentCardLegacyRequest.builder()
            .defendantAccountId(String.valueOf(defendantAccountId))
            .businessUnitId(String.valueOf(businessUnitId))
            .businessUnitUserId(businessUnitUserId)
            .version(version)
            .build();
    }

    private AddPaymentCardLegacyResponse callGateway(AddPaymentCardLegacyRequest request) {

        Response<AddPaymentCardLegacyResponse> gw = gatewayService.postToGateway(
            ADD_PAYMENT_CARD_REQUEST, AddPaymentCardLegacyResponse.class, request, null);

        if (gw.isError()) {
            handleGatewayError(gw);
        }

        if (gw.responseEntity == null) {
            throw new IllegalArgumentException("Legacy response missing");
        }

        return gw.responseEntity;
    }

    private void handleGatewayError(Response<?> gw) {

        log.error(":addPaymentCardRequest: Legacy Gateway error {}", gw.code);

        if (gw.code != null && gw.code.value() == HttpStatus.CONFLICT.value()) {
            throw HttpClientErrorException.create(gw.code, HttpStatus.CONFLICT.getReasonPhrase(), HttpHeaders.EMPTY,
                gw.body == null ? null : gw.body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        }

        if (gw.isException()) {
            log.error(":addPaymentCardRequest: exception", gw.exception);
            throw new IllegalArgumentException("Legacy gateway exception", gw.exception);
        }

        if (gw.isLegacyFailure()) {
            log.error(":addPaymentCardRequest: legacy failure:\n{}", gw.body);
            throw new IllegalArgumentException("Legacy gateway returned failure");
        }

        throw new IllegalArgumentException("Legacy gateway error: " + gw.code);
    }
}
