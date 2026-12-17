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
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsersV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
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

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            validateMinorCreditorSearch(entity);
            MinorCreditorAccountsSearchResponse response = minorCreditorSearchProxy.searchMinorCreditors(entity);
            searchPdplLoggingService.logSearchResults(userState, response);
            return response;
        } else {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public MinorCreditorAccountResponse getMinorCreditorAccount(Long minorCreditorAccountId) {
        log.debug(":getMinorCreditorAccount: id={}", minorCreditorAccountId);

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (!userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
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

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(dateFrom, dateTo, itemTypes);
            GetMinorCreditorHistoryResponse response = minorCreditorSearchProxy.getMinorCreditorHistory(
                minorCreditorAccountId, filters);
            historyPdplLoggingService.logHistoryItems(userState, response);
            return response;
        } else {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public MinorCreditorAccountAtAGlanceResponse getMinorCreditorAtAGlance(Long minorCreditorId) {

        log.debug(":getMinorCreditorAccountAtAGlance: id= {}", minorCreditorId);

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (!userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
        }

        return minorCreditorSearchProxy.getMinorCreditorAtAGlance(minorCreditorId);
    }

    public MinorCreditorAccountHeaderSummaryResponse getMinorCreditorAccountHeaderSummary(
        Long minorCreditorId) {

        log.debug(":getMinorCreditorAccountHeaderSummary: id={}", minorCreditorId);

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            MinorCreditorAccountHeaderSummaryResponse response =
                minorCreditorSearchProxy.getHeaderSummary(minorCreditorId);
            minorCreditorSummaryPdplLoggingService.logIndividualMinorCreditorSummary(minorCreditorId, userState,
                response);
            return response;
        } else {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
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

        if (request == null
            || request.getPayment() == null
            || request.getPayment().getHoldPayment() == null
            || request.getPartyDetails() == null
            || request.getAddress() == null) {
            throw new IllegalArgumentException("Payment, party_details and address groups must be provided");
        }

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();
        if (businessUnitId == null) {
            throw new PermissionNotAllowedException(
                (Short) null,
                PermissionV2.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }
        Short requestedBusinessUnitId = Short.valueOf(businessUnitId);

        MinorCreditorAccountResponse currentAccount =
            minorCreditorSearchProxy.getMinorCreditorAccount(minorCreditorId);

        Short businessUnitIdShort = currentAccount.getBusinessUnitId();

        if (businessUnitIdShort == null
            || !Objects.equals(requestedBusinessUnitId, businessUnitIdShort)) {
            throw new PermissionNotAllowedException(
                requestedBusinessUnitId,
                PermissionV2.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }

        validateUpdatePermissions(
            userState,
            businessUnitIdShort,
            request,
            currentAccount
        );

        String postedBy = userState.getBusinessUnitUserForBusinessUnit(businessUnitIdShort)
            .map(BusinessUnitUserV2::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse(userState.getUsername());

        return minorCreditorSearchProxy.updateMinorCreditorAccount(minorCreditorId, request, ifMatch, postedBy,
            userState.getUsername(), businessUnitIdShort);
    }

    private void validateUpdatePermissions(
        UserStateV2 userState,
        Short businessUnitId,
        PatchMinorCreditorAccountRequest request,
        MinorCreditorAccountResponse currentAccount
    ) {
        boolean holdPaymentChanged = !Objects.equals(
            request.getPayment().getHoldPayment(),
            currentAccount.getPayment().getHoldPayment()
        );

        boolean creditorDetailsChanged =
            haveCreditorDetailsChanged(request, currentAccount);

        if (holdPaymentChanged
            && !userState.hasBusinessUnitUserWithPermission(
            businessUnitId,
            PermissionV2.ADD_AND_REMOVE_PAYMENT_HOLD)) {
            throw new PermissionNotAllowedException(
                businessUnitId,
                PermissionV2.ADD_AND_REMOVE_PAYMENT_HOLD);
        }

        if (creditorDetailsChanged
            && !userState.hasBusinessUnitUserWithPermission(
            businessUnitId,
            PermissionV2.ACCOUNT_MAINTENANCE_MINOR_CREDITOR)) {
            throw new PermissionNotAllowedException(
                businessUnitId,
                PermissionV2.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        }

        if (!creditorDetailsChanged) {
            preserveOmittedBankDetails(request, currentAccount);
        }
    }

    private boolean haveCreditorDetailsChanged(
        PatchMinorCreditorAccountRequest request,
        MinorCreditorAccountResponse currentAccount
    ) {
        return !Objects.equals(
            request.getPartyDetails(),
            currentAccount.getPartyDetails()
        ) || !Objects.equals(
            request.getAddress(),
            currentAccount.getAddress()
        ) || !Objects.equals(
            request.getPayment().getPayByBacs(),
            currentAccount.getPayment().getPayByBacs()
        ) || hasChangedWhenProvided(
            request.getPayment().getAccountName(),
            currentAccount.getPayment().getAccountName()
        ) || hasChangedWhenProvided(
            request.getPayment().getSortCode(),
            currentAccount.getPayment().getSortCode()
        ) || hasChangedWhenProvided(
            request.getPayment().getAccountNumber(),
            currentAccount.getPayment().getAccountNumber()
        ) || hasChangedWhenProvided(
            request.getPayment().getAccountReference(),
            currentAccount.getPayment().getAccountReference()
        );
    }

    private boolean hasChangedWhenProvided(
        String requestedValue,
        String currentValue
    ) {
        return requestedValue != null
            && !Objects.equals(requestedValue, currentValue);
    }

    private void preserveOmittedBankDetails(
        PatchMinorCreditorAccountRequest request,
        MinorCreditorAccountResponse currentAccount
    ) {
        if (request.getPayment().getAccountName() == null) {
            request.getPayment().setAccountName(
                currentAccount.getPayment().getAccountName());
        }

        if (request.getPayment().getSortCode() == null) {
            request.getPayment().setSortCode(
                currentAccount.getPayment().getSortCode());
        }

        if (request.getPayment().getAccountNumber() == null) {
            request.getPayment().setAccountNumber(
                currentAccount.getPayment().getAccountNumber());
        }

        if (request.getPayment().getAccountReference() == null) {
            request.getPayment().setAccountReference(
                currentAccount.getPayment().getAccountReference());
        }
    }

    private MinorCreditorAccountResponse redactBacsDetailsWhenNotPermitted(
        Long minorCreditorAccountId,
        MinorCreditorAccountResponse response,
        UserStateV2 userState
    ) {
        if (response == null || response.getPayment() == null) {
            return response;
        }

        // Fail closed: if the account business unit cannot be confirmed here, redact BACS details.
        Short businessUnitId = response.getBusinessUnitId();
        boolean hasBusinessUnitUser = businessUnitId != null
            && userState.getBusinessUnitUserForBusinessUnit(businessUnitId).isPresent();
        boolean canViewBacs = businessUnitId != null
            && userState.hasBusinessUnitUserWithPermission(businessUnitId, PermissionV2.VIEW_CREDITOR_BACS);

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

    private String summariseBusinessUnits(UserStateV2 userState) {
        if (userState.getDomains() == null || userState.getDomains().isEmpty()) {
            return "[]";
        }

        return userState.getDomains().values().stream()
            .map(DomainBusinessUnitUsersV2::getBusinessUnitUsers)
            .filter(Objects::nonNull)
            .flatMap(List::stream)
            .map(BusinessUnitUserV2::getBusinessUnitId)
            .map(String::valueOf)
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
