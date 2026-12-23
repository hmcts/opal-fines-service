package uk.gov.hmcts.opal.service.legacy;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService.Response;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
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
import uk.gov.hmcts.opal.dto.legacy.search.LegacyMinorCreditorSearchResultsRequest;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyMinorCreditorSearchResultsResponse;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchDefendant;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchResultMinorCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountsSearchResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorSearchRequest;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.generated.model.PayByBacsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentHoldCommon;
import uk.gov.hmcts.opal.mapper.MinorCreditorMapper;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.mapper.legacy.MinorCreditorAccountHeaderSummaryResponseLegacyMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyMinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyMinorCreditorHistoryMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyUpdateMinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.request.UpdateMinorCreditorAccountRequestMapper;
import uk.gov.hmcts.opal.mapper.response.MinorCreditorAccountAtAGlanceResponseMapper;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.service.iface.MinorCreditorServiceInterface;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.LegacyMinorCreditorService")
public class LegacyMinorCreditorService implements MinorCreditorServiceInterface {

    private static final String SEARCH_MINOR_CREDITORS = "searchMinorCreditorAccounts";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_PARTY = "getMinorCreditorAccount";
    private static final String GET_MINOR_CREDITORS_ACCOUNT_AT_A_GLANCE =
        "getMinorCreditorAccountAtAGlance";
    private static final String GET_MINOR_CREDITORS_ACCOUNT_HEADER_SUMMARY =
        "getMinorCreditorAccountHeaderSummary";
    private static final String GET_MINOR_CREDITOR_ACCOUNT_HISTORY = "getMinorCreditorAccountHistory";
    private static final String UPDATE_MINOR_CREDITOR_ACCOUNT = "updateMinorCreditorAccount";

    private final GatewayService gatewayService;
    private final MinorCreditorAccountAtAGlanceResponseMapper atAGlanceResponseMapper;
    private final LegacyMinorCreditorAccountResponseMapper minorCreditorAccountResponseMapper;
    private final CreditorAccountRepository creditorAccountRepository;
    private final MinorCreditorAccountHeaderSummaryResponseLegacyMapper headerSummaryResponseMapper;
    private final UpdateMinorCreditorAccountRequestMapper updateMinorCreditorAccountRequestMapper;
    private final LegacyUpdateMinorCreditorAccountResponseMapper updateMinorCreditorAccountResponseMapper;
    private final LegacyBusinessUnitCodeResolver legacyBusinessUnitCodeResolver;
    private final MinorCreditorMapper minorCreditorMapper;
    private final LegacyMinorCreditorHistoryMapper minorCreditorHistoryMapper;

    @Override
    public MinorCreditorAccountsSearchResponse searchMinorCreditors(MinorCreditorSearchRequest minorCreditorEntity) {

        Response<LegacyMinorCreditorSearchResultsResponse> response =
            gatewayService.postToGateway(SEARCH_MINOR_CREDITORS,
                LegacyMinorCreditorSearchResultsResponse.class,
                createRequest(minorCreditorEntity),
                null
            );

        checkResponseForError(response, "searchMinorCreditors");

        return toMinorSearchDto(response.responseEntity);
    }

    @Override
    public MinorCreditorAccountAtAGlanceResponse getMinorCreditorAtAGlance(Long minorCreditorId) {

        Response<LegacyGetMinorCreditorAccountAtAGlanceResponse> response =
            gatewayService.postToGateway(GET_MINOR_CREDITORS_ACCOUNT_AT_A_GLANCE,
                LegacyGetMinorCreditorAccountAtAGlanceResponse.class,
                LegacyGetMinorCreditorAccountAtAGlanceRequest.builder()
                    .creditorAccountId(String.valueOf(minorCreditorId))
                    .build(),
                null
            );

        if (response.hasErrorResponse()
            && "-20013".equals(response.responseEntity.getErrorResponse().getErrorCode())) {
            throw new EntityNotFoundException("Minor creditor account not found");
        }

        checkResponseForError(response, "getMinorCreditorAtAGlance");

        return atAGlanceResponseMapper.toDto(response.responseEntity);
    }

    @Override
    public MinorCreditorAccountHeaderSummaryResponse getHeaderSummary(Long minorCreditorAccountId) {

        Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> response =
            fetchLegacyHeaderSummary(minorCreditorAccountId);

        checkResponseForError(response, "getHeaderSummary");

        MinorCreditorAccountHeaderSummaryResponse mapped = headerSummaryResponseMapper.toOpal(response.responseEntity);

        Optional<CreditorAccountEntity> creditorAccount = creditorAccountRepository
            .findById(minorCreditorAccountId);
        mapped.setRepayment(creditorAccount.map(CreditorAccountEntity::isRepayment)
            .orElse(false));

        CreditorHeaderLegacy creditor = response.responseEntity.getCreditor();
        mapped.setVersion(creditor.getAccountVersion());
        applyResolvedBusinessUnitCode(mapped, response.responseEntity.getBusinessUnit());

        return mapped;
    }

    private void applyResolvedBusinessUnitCode(
        MinorCreditorAccountHeaderSummaryResponse mapped,
        uk.gov.hmcts.opal.dto.legacy.common.BusinessUnitSummary legacyBusinessUnit
    ) {
        if (mapped.getBusinessUnit() == null || legacyBusinessUnit == null) {
            return;
        }

        mapped.getBusinessUnit().setBusinessUnitCode(
            legacyBusinessUnitCodeResolver.resolve(
                legacyBusinessUnit.getBusinessUnitId(),
                legacyBusinessUnit.getBusinessUnitCode()
            )
        );
    }

    @Override
    public MinorCreditorAccountResponse getMinorCreditorAccount(Long minorCreditorAccountId) {
        Response<LegacyGetMinorCreditorAccountResponse> response =
            gatewayService.postToGateway(
                GET_MINOR_CREDITOR_ACCOUNT_PARTY,
                LegacyGetMinorCreditorAccountResponse.class,
                LegacyGetMinorCreditorAccountRequest.builder()
                    .accountId(String.valueOf(minorCreditorAccountId))
                    .build(),
                null
            );

        checkResponseForError(response, "getMinorCreditorAccount");

        MinorCreditorAccountResponse mappedResponse =
            minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(response.responseEntity);

        if (mappedResponse != null) {
            Optional<CreditorAccountEntity> creditorAccount =
                creditorAccountRepository.findById(minorCreditorAccountId);

            Short businessUnitId = resolveLegacyBusinessUnitId(minorCreditorAccountId);
            mappedResponse.setBusinessUnitId(businessUnitId);

            mappedResponse.setRepayment(
                creditorAccount.map(CreditorAccountEntity::isRepayment).orElse(false)
            );
        }

        return mappedResponse;
    }

    @Override
    public GetMinorCreditorHistoryResponse getMinorCreditorHistory(
        Long minorCreditorAccountId,
        MinorCreditorHistoryFilters filters) {
        LegacyGetMinorCreditorAccountHistoryRequest request =
            minorCreditorHistoryMapper.toLegacyRequest(minorCreditorAccountId, filters);

        Response<MinorCreditorHistoryLegacyResponse> response =
            gatewayService.postToGateway(
                GET_MINOR_CREDITOR_ACCOUNT_HISTORY,
                MinorCreditorHistoryLegacyResponse.class,
                request,
                null
            );

        checkResponseForError(response, "getMinorCreditorHistory");

        if (historyIsEmpty(response.responseEntity)) {
            getMinorCreditorAtAGlance(minorCreditorAccountId); // throws if account is missing
        }

        Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> headerResponse =
            fetchLegacyHeaderSummary(minorCreditorAccountId);
        checkResponseForError(headerResponse, "getMinorCreditorHistory");

        BigInteger version = Optional.ofNullable(headerResponse.responseEntity)
            .map(GetMinorCreditorAccountHeaderSummaryLegacyResponse::getCreditor)
            .map(CreditorHeaderLegacy::getAccountVersion)
            .orElse(null);

        return minorCreditorHistoryMapper.toOpal(response.responseEntity, version);
    }

    @Override
    public MinorCreditorAccountResponse updateMinorCreditorAccount(
        Long minorCreditorAccountId,
        PatchMinorCreditorAccountRequest request,
        BigInteger etag,
        String postedBy,
        String postedByName,
        Short businessUnitId
    ) {
        log.info("Legacy :updateMinorCreditorAccount: id={}", minorCreditorAccountId);

        MinorCreditorAccountResponse creditorAccount = getMinorCreditorAccount(minorCreditorAccountId);
        if (creditorAccount == null) {
            throw new IllegalStateException("Legacy account lookup returned no account details");
        }

        if (request.getPartyDetails() == null) {
            request.setPartyDetails(creditorAccount.getPartyDetails());
        }

        if (request.getAddress() == null) {
            request.setAddress(creditorAccount.getAddress());
        }

        if (request.getPayment() == null) {
            request.setPayment(CreditorAccountPaymentDetailsCommon.builder().build()
                .accountName(creditorAccount.getPayment().getAccountName())
                .sortCode(creditorAccount.getPayment().getSortCode())
                .accountNumber(creditorAccount.getPayment().getAccountNumber())
                .accountReference(creditorAccount.getPayment().getAccountReference()));
        }

        if (request.getPayByBacs() == null) {
            request.setPayByBacs(new PayByBacsCommon()
                .payByBacs(creditorAccount.getPayment().getPayByBacs()));
        }

        if (request.getPaymentHold() == null) {
            request.setPaymentHold(PaymentHoldCommon.builder().build().holdPayment(
                creditorAccount.getPayment().getHoldPayment()));
        }

        LegacyUpdateMinorCreditorAccountRequest legacyRequest =
            updateMinorCreditorAccountRequestMapper.toLegacyUpdateMinorCreditorAccountRequest(
                minorCreditorAccountId,
                businessUnitId,
                postedBy,
                etag,
                request
            );

        Response<LegacyUpdateMinorCreditorAccountResponse> response =
            gatewayService.postToGateway(
                UPDATE_MINOR_CREDITOR_ACCOUNT,
                LegacyUpdateMinorCreditorAccountResponse.class,
                legacyRequest,
                null
            );

        checkResponseForError(response, "updateMinorCreditorAccount");

        return updateMinorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(response.responseEntity);
    }

    private LegacyMinorCreditorSearchResultsRequest createRequest(MinorCreditorSearchRequest request) {
        return LegacyMinorCreditorSearchResultsRequest.builder()
            .businessUnitIds(request.getBusinessUnitIds())
            .creditor(minorCreditorMapper.toCreditor(request.getCreditor()))
            .accountNumber(request.getAccountNumber())
            .activeAccountsOnly(Boolean.TRUE.equals(request.getActiveAccountsOnly()))
            .build();
    }

    private MinorCreditorAccountsSearchResponse toMinorSearchDto(
        LegacyMinorCreditorSearchResultsResponse legacyResponse) {

        if (legacyResponse == null) {
            return MinorCreditorAccountsSearchResponse.builder()
                .count(0)
                .creditorAccounts(List.of())
                .build();
        }

        List<MinorCreditorAccountSearchResultMinorCreditor> mappedAccounts = Optional
            .ofNullable(legacyResponse.getCreditorAccounts())
            .orElse(List.of())
            .stream()
            .map(legacy -> MinorCreditorAccountSearchResultMinorCreditor.builder()
                .creditorAccountId(formatMinorCreditorAccountId(legacy.getCreditorAccountId()))
                .accountNumber(legacy.getAccountNumber())
                .organisation(legacy.isOrganisation())
                .organisationName(legacy.getOrganisationName())
                .firstnames(legacy.getFirstnames())
                .surname(legacy.getSurname())
                .addressLine1(legacy.getAddressLine1())
                .postcode(legacy.getPostcode())
                .businessUnitName(legacy.getBusinessUnitName())
                .businessUnitId(legacy.getBusinessUnitId())
                .accountBalance(BigDecimal.valueOf(legacy.getAccountBalance()))
                .defendant(
                    legacy.getDefendant() == null ? null :
                        MinorCreditorAccountSearchDefendant.builder()
                            .defendantAccountId(legacy.getDefendant().getDefendantAccountId())
                            .organisation(legacy.getDefendant().isOrganisation())
                            .organisationName(legacy.getDefendant().getOrganisationName())
                            .firstnames(legacy.getDefendant().getFirstnames())
                            .surname(legacy.getDefendant().getSurname())
                            .build()
                )
                .build())
            .toList();

        return MinorCreditorAccountsSearchResponse.builder()
            .count(legacyResponse.getCount())
            .creditorAccounts(mappedAccounts)
            .build();
    }

    private static boolean historyIsEmpty(MinorCreditorHistoryLegacyResponse response) {
        return response != null
            && (response.getHistoryItems() == null || response.getHistoryItems().isEmpty());
    }

    private static <T> void checkResponseForError(Response<T> response, String method) {
        if (response.isError()) {
            log.error(":{}: Legacy Gateway response: HTTP Response Code {}", method, response.code);
            if (response.isException()) {
                log.error(":{}: Exception Message:", method, response.exception);
                throw createGatewayException(response.code, "Legacy gateway exception", response.body,
                    response.exception);
            } else if (response.isLegacyFailure()) {
                log.error(":{}: Legacy Failure: Body:\n{}", method, response.body);
                throw createGatewayException(response.code, "Legacy gateway returned failure", response.body, null);
            } else if (response.body == null) {
                log.info("Account not found");
                throw new EntityNotFoundException(method + " Account not found");
            }
            log.error(":{}: Legacy Gateway Error: Body:\n{}", method, response.body);
            throw createGatewayException(response.code, "Legacy gateway error", response.body, null);
        } else if (response.isSuccessful()) {
            log.info(":{}: Legacy Gateway response: Success.", method);
        }
    }

    private static RuntimeException createGatewayException(
        HttpStatusCode status,
        String fallbackStatusText,
        String responseBody,
        Throwable exception
    ) {
        HttpStatusCode statusCode =
            status == null || status == HttpStatus.OK ? HttpStatus.INTERNAL_SERVER_ERROR : status;
        String statusText =
            exception != null && exception.getMessage() != null ? exception.getMessage() : fallbackStatusText;
        byte[] body = responseBody == null ? "null".getBytes(StandardCharsets.UTF_8)
            : responseBody.getBytes(StandardCharsets.UTF_8);
        return HttpServerErrorException.create(statusCode, statusText, HttpHeaders.EMPTY, body, StandardCharsets.UTF_8);
    }

    // TODO: Temporary workaround:
    //  Legacy search returns unprefixed creditor IDs, but the detail endpoints require the canonical legacy format
    private String formatMinorCreditorAccountId(String minorCreditorAccountId) {
        if (minorCreditorAccountId == null || !minorCreditorAccountId.matches("[0-9]{11,13}")) {
            return minorCreditorAccountId;
        }

        return "2" + StringUtils.leftPad(minorCreditorAccountId, 13, '0');
    }

    private Short resolveLegacyBusinessUnitId(Long minorCreditorAccountId) {
        try {
            Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> response =
                fetchLegacyHeaderSummary(minorCreditorAccountId);

            if (response != null) {
                checkResponseForError(response, "resolveLegacyBusinessUnitId");

                if (response.isSuccessful() && response.responseEntity != null
                    && response.responseEntity.getBusinessUnit() != null) {
                    return Short.parseShort(response.responseEntity.getBusinessUnit().getBusinessUnitId());
                }
            }
        } catch (RuntimeException exception) {
            log.warn(":resolveLegacyBusinessUnitId: Unable to resolve business unit for creditor account {}, cause={}",
                minorCreditorAccountId, exception.getClass().getSimpleName());
            return null;
        }

        log.warn(":resolveLegacyBusinessUnitId: Missing or unsuccessful legacy business unit for creditor account {}",
            minorCreditorAccountId);
        return null;
    }

    private Response<GetMinorCreditorAccountHeaderSummaryLegacyResponse> fetchLegacyHeaderSummary(Long accountId) {
        return gatewayService.postToGateway(GET_MINOR_CREDITORS_ACCOUNT_HEADER_SUMMARY,
            GetMinorCreditorAccountHeaderSummaryLegacyResponse.class,
            GetMinorCreditorAccountHeaderSummaryLegacyRequest.builder()
                .creditorAccountId(String.valueOf(accountId))
                .build(),
            null
        );
    }
}
