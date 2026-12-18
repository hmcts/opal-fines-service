package uk.gov.hmcts.opal.service.legacy;

import static uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountBuilders.toEnforcementStatusResponse;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService.Response;
import uk.gov.hmcts.opal.dto.EnforcementStatus;
import uk.gov.hmcts.opal.generated.model.AddEnforcementRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.AddEnforcementResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.EnforcementInstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementPostedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementResultResponseDefendantAccount;
import uk.gov.hmcts.opal.dto.legacy.AddDefendantAccountEnforcementLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.AddDefendantAccountEnforcementLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountEnforcementStatusResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyRemoveDefendantAccountEnforcementHoldRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyRemoveDefendantAccountEnforcementHoldResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTerms;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType;
import uk.gov.hmcts.opal.dto.legacy.LegacyPostedDetails;
import uk.gov.hmcts.opal.dto.legacy.ResultResponsesLegacy;
import uk.gov.hmcts.opal.dto.legacy.common.CourtReference;
import uk.gov.hmcts.opal.generated.model.RemoveEnforcementHoldRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.RemoveEnforcementHoldResponseDefendantAccount;
import uk.gov.hmcts.opal.service.iface.DefendantAccountEnforcementServiceInterface;
import uk.gov.hmcts.opal.service.opal.CourtService;
import uk.gov.hmcts.opal.mapper.legacy.LegacyRemoveDefendantEnforcementHoldMapper;
import uk.gov.hmcts.opal.util.VersionUtils;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.LegacyDefendantAccountEnforcementService")
public class LegacyDefendantAccountEnforcementService implements DefendantAccountEnforcementServiceInterface {

    public static final String ADD_ENFORCEMENT = "addDefendantAccountEnforcement";
    public static final String GET_ENFORCEMENT_STATUS = "getDefendantAccountEnforcementStatus";
    public static final String REMOVE_ENFORCEMENT_HOLD = "removeDefendantAccountEnforcementHold";
    private static final String LEGACY_FAILURE_MESSAGE = "Legacy exception thrown during addEnforcement";

    private final GatewayService gatewayService;
    private final CourtService courtService;
    private final LegacyRemoveDefendantEnforcementHoldMapper removeEnforcementHoldMapper;

    /* This is probably common code that will be needed across multiple Legacy requests to get
    Defendant Account details. */
    public static LegacyGetDefendantAccountRequest createGetDefendantAccountRequest(String defendantAccountId) {
        return LegacyGetDefendantAccountRequest.builder()
            .defendantAccountId(defendantAccountId)
            .build();
    }

    @Override
    public AddEnforcementResponseDefendantAccount addEnforcement(Long defendantAccountId,
                                                 Short businessUnitId,
                                                 String businessUnitUserId,
                                                 String ifMatch,
                                                 AddEnforcementRequestDefendantAccount request) {

        // build legacy request object
        AddDefendantAccountEnforcementLegacyRequest legacyRequest =
            AddDefendantAccountEnforcementLegacyRequest.builder()
                .defendantAccountId(String.valueOf(defendantAccountId))
                .businessUnitId(String.valueOf(businessUnitId))
                .businessUnitUserId(businessUnitUserId)
                .version(VersionUtils.extractBigInteger(ifMatch))
                .resultId(request != null && request.getResultId() != null ? request.getResultId().getValue() : null)
                .enforcementResultResponses(
                    mapResultResponses(request != null ? request.getEnforcementResultResponses() : null))
                //.paymentTerms(mapPaymentTerms(request == null ? null : request.getPaymentTerms().orElse(null)))
                .paymentTerms(mapPaymentTerms(
                    request == null ? null : request.getPaymentTerms().orElse(null),
                    businessUnitUserId))
                .build();

        Response<AddDefendantAccountEnforcementLegacyResponse> response;
        try {
            response = gatewayService.postToGateway(ADD_ENFORCEMENT, AddDefendantAccountEnforcementLegacyResponse.class,
                legacyRequest, null);
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, LEGACY_FAILURE_MESSAGE, e);
        }

        if (response.isError()) {
            log.error(":AddEnforcement: Legacy error HTTP {}", response.code);
            if (response.isException()) {
                log.error(":AddEnforcement: exception:", response.exception);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, response.exception.getMessage(),
                    response.exception);
            } else if (response.hasErrorResponse()) {
                log.error(":AddEnforcement: legacy error response: \n{}", response.body);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, LEGACY_FAILURE_MESSAGE);
            } else if (response.isLegacyFailure()) {
                log.error(":AddEnforcement: legacy failure body:\n{}", response.body);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, LEGACY_FAILURE_MESSAGE);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unknown error during addEnforcement");
        } else if (response.isSuccessful()) {
            log.info(":AddEnforcement: Legacy success.");
        }

        AddDefendantAccountEnforcementLegacyResponse enforcementResponse = response.responseEntity;

        return AddEnforcementResponseDefendantAccount.builder().enforcementId(enforcementResponse.getEnforcementId())
            .defendantAccountId(enforcementResponse.getDefendantAccountId())
            .version(enforcementResponse.getVersion())
            .build();

    }

    @Override
    public RemoveEnforcementHoldResponseDefendantAccount removeEnforcementHold(
        Long defendantAccountId,
        Short businessUnitId,
        String businessUnitUserId,
        String ifMatch,
        RemoveEnforcementHoldRequestDefendantAccount request) {

        LegacyRemoveDefendantAccountEnforcementHoldRequest legacyRequest =
            removeEnforcementHoldMapper.toLegacyRequest(
                defendantAccountId,
                businessUnitId,
                businessUnitUserId,
                ifMatch,
                request
            );

        Response<LegacyRemoveDefendantAccountEnforcementHoldResponse> response =
            gatewayService.postToGateway(
                REMOVE_ENFORCEMENT_HOLD,
                LegacyRemoveDefendantAccountEnforcementHoldResponse.class,
                legacyRequest,
                null
            );

        if (response.isError()) {
            log.error(":RemoveEnforcementHold: Legacy error HTTP {}", response.code);

            if (response.isException()) {
                log.error(":RemoveEnforcementHold: exception:", response.exception);
                throw new RuntimeException("Legacy exception during removeEnforcementHold", response.exception);
            } else if (response.isLegacyFailure()) {
                log.error(":RemoveEnforcementHold: legacy failure body:\n{}", response.body);
                throw new RuntimeException("Legacy failure during removeEnforcementHold");
            }

            throw new RuntimeException("Unknown error during removeEnforcementHold");
        }

        if (response.isSuccessful()) {
            log.info(":RemoveEnforcementHold: Legacy success.");
            return removeEnforcementHoldMapper.toOpalResponse(response.responseEntity);
        }

        throw new IllegalStateException("Unexpected response state during removeEnforcementHold");
    }

    private List<ResultResponsesLegacy> mapResultResponses(List<EnforcementResultResponseDefendantAccount> responses) {
        if (responses == null || responses.isEmpty()) {
            return Collections.emptyList();
        }
        return responses.stream()
            .filter(Objects::nonNull)
            .map(r -> ResultResponsesLegacy.builder()
                .parameterName(r.getParameterName())
                .response(r.getResponse())
                .build())
            .collect(Collectors.toList());
    }

    private LegacyPaymentTerms mapPaymentTerms(EnforcementPaymentTermsCommonStrict pt, String businessUnitUserId) {
        if (pt == null) {
            return null;
        }

        return LegacyPaymentTerms.builder()
            .daysInDefault(pt.getDaysInDefault().orElse(null))
            .dateDaysInDefaultImposed(pt.getDateDaysInDefaultImposed().orElse(null))
            .extension(Boolean.TRUE.equals(pt.getExtension()))
            .reasonForExtension(pt.getReasonForExtension().orElse(null))
            .paymentTermsType(mapLegacyPaymentTermsType(pt.getPaymentTermsType()))
            .effectiveDate(pt.getEffectiveDate().orElse(null))
            .instalmentPeriod(mapLegacyInstalmentPeriod(pt.getInstalmentPeriod().orElse(null)))
            .lumpSumAmount(pt.getLumpSumAmount().orElse(null))
            .instalmentAmount(pt.getInstalmentAmount().orElse(null))
            .postedDetails(mapLegacyPostedDetails(pt.getPostedDetails().orElse(null), businessUnitUserId))
            .build();
    }

    private LegacyPostedDetails mapLegacyPostedDetails(EnforcementPostedDetailsCommonStrict pd, String businessUnitUserId) {
        if (pd == null) {
            return null;
        }
        LegacyPostedDetails lpd = new LegacyPostedDetails();
        lpd.setPostedDate(pd.getPostedDate());
        //lpd.setPostedBy(businessUnitUserId);
        lpd.setPostedBy(pd.getPostedBy().orElse(businessUnitUserId));
        lpd.setPostedByName(pd.getPostedByName().orElse(null));
        return lpd;
    }

    private LegacyPaymentTermsType mapLegacyPaymentTermsType(EnforcementPaymentTermsTypeCommonStrict modern) {
        if (modern == null || modern.getPaymentTermsTypeCode() == null) {
            return null;
        }
        String code = modern.getPaymentTermsTypeCode().getValue();
        LegacyPaymentTermsType lpt = new LegacyPaymentTermsType();
        lpt.setPaymentTermsTypeCode(mapPaymentTermsTypeCodeEnum(code));
        return lpt;
    }

    private LegacyInstalmentPeriod mapLegacyInstalmentPeriod(EnforcementInstalmentPeriodCommonStrict modern) {
        if (modern == null || modern.getInstalmentPeriodCode() == null) {
            return null;
        }
        String code = modern.getInstalmentPeriodCode().getValue();
        LegacyInstalmentPeriod lip = new LegacyInstalmentPeriod();
        lip.setInstalmentPeriodCode(mapInstalmentPeriodCodeEnum(code));
        return lip;
    }

    private LegacyPaymentTermsType.PaymentTermsTypeCode mapPaymentTermsTypeCodeEnum(String code) {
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

    private LegacyInstalmentPeriod.InstalmentPeriodCode mapInstalmentPeriodCodeEnum(String code) {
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


    @Override
    public EnforcementStatus getEnforcementStatus(Long defendantAccountId) {
        log.debug(":getEnforcementStatus: id: {}", defendantAccountId);

        try {

            Response<LegacyGetDefendantAccountEnforcementStatusResponse> response = gatewayService.postToGateway(
                GET_ENFORCEMENT_STATUS, LegacyGetDefendantAccountEnforcementStatusResponse.class,
                createGetDefendantAccountRequest(defendantAccountId.toString()), null);

            if (response.isError()) {
                log.error(":getEnforcementStatus: Legacy Gateway response: HTTP Response Code: {}", response.code);
                if (response.isException()) {
                    log.error(":getEnforcementStatus:", response.exception);
                } else if (response.isLegacyFailure()) {
                    log.error(":getEnforcementStatus: Legacy Gateway: body: \n{}", response.body);
                    LegacyGetDefendantAccountEnforcementStatusResponse responseEntity = response.responseEntity;
                    log.error(":getEnforcementStatus: Legacy Gateway: entity: \n{}", responseEntity.toXml());
                }
            } else if (response.isSuccessful()) {
                log.info(":getEnforcementStatus: Legacy Gateway response: Success.");
            }

            LegacyGetDefendantAccountEnforcementStatusResponse enforcementStatus = response.responseEntity;
            populateCourtCode(enforcementStatus);
            return toEnforcementStatusResponse(enforcementStatus, null);

        } catch (RuntimeException e) {
            log.error(":getEnforcementStatus: problem with call to Legacy: {}", e.getClass().getName());
            log.error(":getEnforcementStatus:", e);
            throw e;
        }
    }

    private void populateCourtCode(LegacyGetDefendantAccountEnforcementStatusResponse enforcementStatus) {
        Optional.ofNullable(enforcementStatus)
            .map(es -> es.getEnforcementOverview())
            .map(eo -> eo.getEnforcementCourt()).ifPresent(this::populateCourtCode);

    }

    private void populateCourtCode(CourtReference courtRef) {
        courtRef.setCourtCode(courtService.getCourtById(courtRef.getCourtId()).getCourtCode());
    }

}
