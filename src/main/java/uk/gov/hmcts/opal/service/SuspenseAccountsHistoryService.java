package uk.gov.hmcts.opal.service;

import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.MANAGE_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.VIEW_SUSPENSE_ITEMS;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.generated.model.SuspenseItemHistoryCommonStrict;
import uk.gov.hmcts.opal.service.iface.SuspenseAccountsHistoryServiceInterface;
import uk.gov.hmcts.opal.service.proxy.SuspenseAccountsHistoryServiceProxy;

@Service
@Slf4j(topic = "opal.SuspenseAccountsSummaryService")
@RequiredArgsConstructor
public class SuspenseAccountsHistoryService implements SuspenseAccountsHistoryServiceInterface {

    private final SuspenseAccountsHistoryServiceProxy suspenseAccountHistoryServiceProxy;

    private final UserStateService userStateService;

    @Override
    public SuspenseItemHistoryCommonStrict getSuspenseItemHistory(Short businessUnitId, Long suspenseItemId) {

        log.debug("getSuspenseItemHistory businessUnitId: {}, suspenseItemId: {}",
            businessUnitId, suspenseItemId);

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        if (userState.hasBusinessUnitUserWithAnyPermission(businessUnitId,
            VIEW_SUSPENSE_ITEMS, MANAGE_SUSPENSE_ITEMS)) {
            return suspenseAccountHistoryServiceProxy.getSuspenseItemHistory(businessUnitId, suspenseItemId);
        } else {
            throw new PermissionNotAllowedException(VIEW_SUSPENSE_ITEMS, MANAGE_SUSPENSE_ITEMS);
        }
    }
}
