package uk.gov.hmcts.opal.service;

import static org.springframework.util.StringUtils.hasText;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.exception.UnprocessableException;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountResponseMinorCreditorPayment;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountsSearchResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorSearchRequest;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.service.opal.MinorCreditorHistoryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorSearchPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorSummaryPdplLoggingService;
import uk.gov.hmcts.opal.service.proxy.MinorCreditorSearchProxy;

@Service
@Slf4j(topic = "opal.MinorCreditorService")
@RequiredArgsConstructor
public class MinorCreditorService {

    private final MinorCreditorSearchProxy minorCreditorSearchProxy;

    private final UserStateService userStateService;

    private final MinorCreditorHistoryPdplLoggingService historyPdplLoggingService;
    private final MinorCreditorPdplLoggingService pdplLoggingService;
    private final MinorCreditorSearchPdplLoggingService searchPdplLoggingService;

    private final MinorCreditorSummaryPdplLoggingService minorCreditorSummaryPdplLoggingService;

    public MinorCreditorAccountsSearchResponse searchMinorCreditors(MinorCreditorSearchRequest entity) {
        log.debug(":searchMinorCreditor:");

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            validateMinorCreditorSearch(entity);
            MinorCreditorAccountsSearchResponse response = minorCreditorSearchProxy.searchMinorCreditors(entity);
            searchPdplLoggingService.logSearchResults(userState, response);
            return response;
        } else {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public MinorCreditorAccountResponse getMinorCreditorAccount(Long minorCreditorAccountId) {
        log.debug(":getMinorCreditorAccount: id={}", minorCreditorAccountId);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (!userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }

        MinorCreditorAccountResponse response =
            minorCreditorSearchProxy.getMinorCreditorAccount(minorCreditorAccountId);
        response = redactBacsDetailsWhenNotPermitted(minorCreditorAccountId, response, userState);
        pdplLoggingService.logIndividualMinorCreditor(userState, response);
        return response;
    }

    public GetMinorCreditorHistoryResponse getMinorCreditorHistory(
        Long minorCreditorAccountId,
        LocalDate dateFrom,
        LocalDate dateTo,
        List<String> itemTypes) {
        log.debug(":getMinorCreditorHistory: id={}", minorCreditorAccountId);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(dateFrom, dateTo, itemTypes);
            GetMinorCreditorHistoryResponse response = minorCreditorSearchProxy.getMinorCreditorHistory(
                minorCreditorAccountId, filters);
            historyPdplLoggingService.logHistoryItems(userState, response);
            return response;
        } else {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public MinorCreditorAccountAtAGlanceResponse getMinorCreditorAtAGlance(Long minorCreditorId) {

        log.debug(":getMinorCreditorAccountAtAGlance: id= {}", minorCreditorId);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (!userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }

        return minorCreditorSearchProxy.getMinorCreditorAtAGlance(minorCreditorId);
    }

    public MinorCreditorAccountHeaderSummaryResponse getMinorCreditorAccountHeaderSummary(
        Long minorCreditorId) {

        log.debug(":getMinorCreditorAccountHeaderSummary: id={}", minorCreditorId);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            MinorCreditorAccountHeaderSummaryResponse response =
                minorCreditorSearchProxy.getHeaderSummary(minorCreditorId);
            minorCreditorSummaryPdplLoggingService.logIndividualMinorCreditorSummary(minorCreditorId, userState,
                response);
            return response;
        } else {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public MinorCreditorAccountResponse updateMinorCreditorAccount(
        Long minorCreditorId,
        PatchMinorCreditorAccountRequest request,
        BigInteger ifMatch,
        String businessUnitId) {
        log.debug(":updateMinorCreditorAccount:");

        if (ifMatch == null) {
            throw new ResourceConflictException(
                "CreditorAccount", minorCreditorId, "If-Match header is required", null);
        }

        if (request == null || (request.getPartyDetails() == null && request.getAddress() == null
            && request.getPayment() == null && request.getPayByBacs() == null
            && request.getPaymentHold() == null)) {
            throw new IllegalArgumentException("At least one update section must be provided");
        }

        UserState userState = userStateService.getUserStateV1FromSecurityContext();
        if (businessUnitId == null) {
            throw new PermissionNotAllowedException(
                (Short) null,
                FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }
        Short requestedBusinessUnitId = Short.valueOf(businessUnitId);

        MinorCreditorAccountResponse currentAccount =
            minorCreditorSearchProxy.getMinorCreditorAccount(minorCreditorId);

        Short businessUnitIdShort = currentAccount.getBusinessUnitId();

        if (businessUnitIdShort == null
            || !Objects.equals(requestedBusinessUnitId, businessUnitIdShort)) {
            throw new PermissionNotAllowedException(
                requestedBusinessUnitId,
                FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }

        validateUpdatePermissions(
            userState,
            businessUnitIdShort,
            request
        );

        if (request.getPayment() != null || request.getPayByBacs() != null) {
            validateResultingBacsDetails(currentAccount, request);
        }

        String postedBy = userState.getBusinessUnitUserForBusinessUnit(businessUnitIdShort)
            .map(uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse(userState.getUserName());

        return minorCreditorSearchProxy.updateMinorCreditorAccount(minorCreditorId, request, ifMatch, postedBy,
            userState.getUserName(), businessUnitIdShort);
    }

    private void validateResultingBacsDetails(
        MinorCreditorAccountResponse currentAccount,
        PatchMinorCreditorAccountRequest request
    ) {
        MinorCreditorAccountResponseMinorCreditorPayment currentPaymentDetails = currentAccount.getPayment();
        boolean payByBacsAfterUpdate;
        if (request.getPayByBacs() != null) {
            payByBacsAfterUpdate = Boolean.TRUE.equals(request.getPayByBacs().getPayByBacs());
        } else {
            payByBacsAfterUpdate = currentPaymentDetails != null
                && Boolean.TRUE.equals(currentPaymentDetails.getPayByBacs());
        }

        if (!payByBacsAfterUpdate) {
            return;
        }

        boolean hasCompletePaymentDetails;
        if (request.getPayment() != null) {
            hasCompletePaymentDetails = hasCompleteBankDetails(
                request.getPayment().getAccountName(),
                request.getPayment().getSortCode(),
                request.getPayment().getAccountNumber(),
                request.getPayment().getAccountReference()
            );
        } else {
            hasCompletePaymentDetails = currentPaymentDetails != null && hasCompleteBankDetails(
                currentPaymentDetails.getAccountName(),
                currentPaymentDetails.getSortCode(),
                currentPaymentDetails.getAccountNumber(),
                currentPaymentDetails.getAccountReference()
            );
        }

        if (!hasCompletePaymentDetails) {
            throw new UnprocessableException(
                "When pay_by_bacs.pay_by_bacs is true, payment account details must be provided and non-blank");
        }
    }

    private boolean hasCompleteBankDetails(
        String accountName,
        String sortCode,
        String accountNumber,
        String accountReference
    ) {
        return hasText(accountName) && hasText(sortCode) && hasText(accountNumber) && hasText(accountReference);
    }

    private void validateUpdatePermissions(
        UserState userState,
        Short businessUnitId,
        PatchMinorCreditorAccountRequest request
    ) {
        if (request.getPaymentHold() != null && !userState.hasBusinessUnitUserWithPermission(
            businessUnitId, FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD)) {
            throw new PermissionNotAllowedException(
                businessUnitId, FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        }

        boolean creditorDetailsIncluded = request.getPartyDetails() != null
            || request.getAddress() != null
            || request.getPayment() != null
            || request.getPayByBacs() != null;

        if (creditorDetailsIncluded && !userState.hasBusinessUnitUserWithPermission(
            businessUnitId, FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR)) {
            throw new PermissionNotAllowedException(
                businessUnitId, FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }
    }

    private MinorCreditorAccountResponse redactBacsDetailsWhenNotPermitted(
        Long minorCreditorAccountId,
        MinorCreditorAccountResponse response,
        UserState userState
    ) {
        if (response == null || response.getPayment() == null) {
            return response;
        }

        // Fail closed: if the account business unit cannot be confirmed here, redact BACS details.
        Short businessUnitId = response.getBusinessUnitId();
        boolean hasBusinessUnitUser = businessUnitId != null
            && userState.getBusinessUnitUserForBusinessUnit(businessUnitId).isPresent();
        boolean canViewBacs = businessUnitId != null
            && userState.hasBusinessUnitUserWithPermission(businessUnitId, FinesPermission.VIEW_CREDITOR_BACS);

        log.debug(":redactBacsDetailsWhenNotPermitted: id={}, businessUnitId={}, hasBusinessUnitUser={}, "
                + "canViewBacs={}, availableBusinessUnits={}",
            minorCreditorAccountId,
            businessUnitId,
            hasBusinessUnitUser,
            canViewBacs,
            summariseBusinessUnits(userState));

        if (canViewBacs) {
            return response;
        }

        response.getPayment().setSortCode(null);
        response.getPayment().setAccountNumber(null);
        response.getPayment().setAccountName(null);
        response.getPayment().setAccountReference(null);
        return response;
    }

    private String summariseBusinessUnits(UserState userState) {
        if (userState.getBusinessUnitUser() == null || userState.getBusinessUnitUser().isEmpty()) {
            return "[]";
        }

        return userState.getBusinessUnitUser().stream()
            .map(businessUnitUser -> String.valueOf(businessUnitUser.getBusinessUnitId()))
            .sorted()
            .collect(Collectors.joining(",", "[", "]"));
    }

    private void validateMinorCreditorSearch(MinorCreditorSearchRequest entity) {
        MinorCreditorAccountSearchCreditor creditor = entity.getCreditor();
        if (hasText(entity.getAccountNumber()) && creditor != null) {
            throw new IllegalArgumentException("No other fields can be populated when accountNumber is populated");
        }
        if (creditor != null && hasText(creditor.getForenames()) && !hasText(creditor.getSurname())) {
            throw new IllegalArgumentException("Surname must be populated when forenames is populated");
        }
    }
}
