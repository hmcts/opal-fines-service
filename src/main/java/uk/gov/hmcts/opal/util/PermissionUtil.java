package uk.gov.hmcts.opal.util;

import java.util.List;
import java.util.Optional;
import org.springframework.security.access.AccessDeniedException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.spring.security.OpalJwtAuthenticationToken;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsersV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.reference.BusinessUnitReferenceData;
import uk.gov.hmcts.opal.service.UserStateService;

public class PermissionUtil {

    public static BusinessUnitUserV2 getRequiredBusinessUnitUser(UserStateV2 userState, Short businessUnitId) {
        return userState.getBusinessUnitUserForBusinessUnit(businessUnitId).orElseThrow(() -> new
            AccessDeniedException("User does not have assigned permissions in business unit: " + businessUnitId));
    }

    public static BusinessUnitUserV2 getRequiredBusinessUnitUser(DomainBusinessUnitUsers businessUnitUsers,
        return userState.getDomainBusinessUnitUsers(Domain.FINES)
            .getBusinessUnitUserForBusinessUnit(businessUnitId)
            .orElseThrow(() -> new AccessDeniedException(
                "User does not have assigned permissions in business unit: " + businessUnitId));
    }

    public static BusinessUnitUserV2 getRequiredBusinessUnitUser(DomainBusinessUnitUsersV2 businessUnitUsers,
        Short businessUnitId) {
         return userState.getDomainBusinessUnitUsers(Domain.FINES)
            .getBusinessUnitUserForBusinessUnit(businessUnitId)
            .orElseThrow(() -> new AccessDeniedException(
                "User does not have assigned permissions in business unit: " + businessUnitId));
    }

    public static boolean checkBusinessUnitUserHasPermission(BusinessUnitUserV2 businessUnitUser,
                                                             FinesPermission permission) {
    public static void checkPermissionInBusinessUnit(FinesPermission finesPermission, Short businessUnitId) {
        OpalJwtAuthenticationToken token = SecurityUtil.getOpalJwtAuthenticationTokenForCurrentUser();
        if (!token.hasPermissionInBusinessUnit(finesPermission, businessUnitId)) {
            throw new AccessDeniedException("User does not have the required permission: "
                + finesPermission.getDescription() + " in business unit: " + businessUnitId);
        }
    }

    public static boolean checkBusinessUnitUserHasPermission(BusinessUnitUser businessUnitUser,
        FinesPermission permission) {
        if (businessUnitUser.doesNotHavePermission(permission)) {
            throw new AccessDeniedException(
                "User does not have the required permission: "
                    + permission.getPermissionName());
        }
        return true;
    }

    public static boolean checkAnyBusinessUnitUserHasPermission(UserStateV2 userState, FinesPermission permission) {
        if (userState.noBusinessUnitUserHasPermission(permission)) {
            throw new AccessDeniedException(
                "User does not have the required permission: "
                    + permission.getPermissionName());
        }
        return true;
    }

    public static List<BusinessUnitReferenceData> filterBusinessUnitsByPermission(
        UserStateService userStateService,
        List<BusinessUnitReferenceData> refData,
        Optional<FinesPermission> optPermission) {

        return optPermission.map(
            permission -> {
                UserStateV2.UserBusinessUnits userBusinessUnits = userStateService
                    .getUserStateFromSecurityContext()
                    .getDomainBusinessUnitUsers(Domain.FINES)
                    .allBusinessUnitUsersWithPermission(permission);
                return refData
                    .stream()
                    .filter(bu -> userBusinessUnits
                        .containsBusinessUnit(bu.getBusinessUnitId()))
                    .toList();
            }).orElse(refData);
    }
}
