package uk.gov.hmcts.opal.service;

import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.generated.model.AddPartyRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.DefendantAccountParty;
import uk.gov.hmcts.opal.generated.model.DefendantAccountParty.DefendantAccountPartyTypeEnum;
import uk.gov.hmcts.opal.generated.model.PartyResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.RemoveDefendantAccountPartyRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.RemoveDefendantAccountPartyResponseDefendantAccount;
import uk.gov.hmcts.opal.service.opal.DefendantAccountPartyPdplLoggingService;
import uk.gov.hmcts.opal.service.proxy.DefendantAccountPartyServiceProxy;
import uk.gov.hmcts.opal.util.FeatureFlags;

@Service
@Slf4j(topic = "opal.DefendantAccountPartyService")
@RequiredArgsConstructor
public class DefendantAccountPartyService {

    private final DefendantAccountPartyServiceProxy defendantAccountPartyServiceProxy;

    private final UserStateService userStateService;

    private final DefendantAccountPartyPdplLoggingService pdplLoggingService;
    private final FeatureToggleApi featureToggleApi;
    private final TransactionTemplate transactionTemplate;

    public PartyResponseDefendantAccount getDefendantAccountParty(
        Long defendantAccountId,
        Long defendantAccountPartyId) {

        log.debug(":getDefendantAccountParty:");

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)) {
            PartyResponseDefendantAccount response = defendantAccountPartyServiceProxy.getDefendantAccountParty(
                defendantAccountId,
                defendantAccountPartyId);
            pdplLoggingService.queuePdpoForViewedParty(response, userState);
            return response;
        } else {
            throw new PermissionNotAllowedException(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        }
    }

    public PartyResponseDefendantAccount addDefendantAccountParty(
        Long defendantAccountId, String ifMatch,
        String businessUnitId, AddPartyRequestDefendantAccount request) {

        log.debug(":addDefendantAccountParty: buId: {},  request: \n{}", businessUnitId, request);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        short buId = Short.parseShort(businessUnitId);

        String postedBy = userState.getBusinessUnitUserForBusinessUnit(buId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse(userState.getUserName());

        if (userState.hasBusinessUnitUserWithPermission(buId,
                                                        FinesPermission.ACCOUNT_MAINTENANCE)) {
            boolean useStrictPdplHandling = featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
                FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
            Supplier<PartyResponseDefendantAccount> addAndLog = () -> {
                PartyResponseDefendantAccount response = defendantAccountPartyServiceProxy.addDefendantAccountParty(
                    defendantAccountId, businessUnitId, getBusinessUnitUserIdForBusinessUnit(userState, buId),
                    postedBy, userState.getUserName(), ifMatch, request);
                queuePdpoIfNonPayingParentGuardian(request, response, userState, useStrictPdplHandling);
                return response;
            };
            return useStrictPdplHandling ? transactionTemplate.execute(status -> addAndLog.get()) : addAndLog.get();

        } else {
            throw new PermissionNotAllowedException(buId, FinesPermission.ACCOUNT_MAINTENANCE);
        }
    }

    private void queuePdpoIfNonPayingParentGuardian(AddPartyRequestDefendantAccount request,
        PartyResponseDefendantAccount response, UserState userState, boolean useStrictPdplHandling) {

        if (isNonPayingParentGuardian(request)) {
            String partyId = requireAddedPartyId(response);
            if (useStrictPdplHandling) {
                pdplLoggingService.logAddedParentGuardianOrThrow(partyId, userState);
            } else if (!pdplLoggingService.logAddedParentGuardian(partyId, userState)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to queue Parent/Guardian PDPO log");
            }
        }
    }

    private boolean isNonPayingParentGuardian(AddPartyRequestDefendantAccount request) {
        DefendantAccountParty party = request.getDefendantAccountParty();
        return party.getDefendantAccountPartyType() == DefendantAccountPartyTypeEnum.PARENT_GUARDIAN
            && Boolean.FALSE.equals(party.getIsDebtor());
    }

    private String requireAddedPartyId(PartyResponseDefendantAccount response) {
        String partyId = response.getDefendantAccountParty().getPartyDetails().getPartyId();
        if (partyId == null || partyId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Unable to record required Parent/Guardian PDPO log");
        }

        return partyId;
    }


    public PartyResponseDefendantAccount replaceDefendantAccountParty(
        Long defendantAccountId, Long defendantAccountPartyId, String ifMatch,
        String businessUnitId, DefendantAccountParty request) {

        log.debug(":replaceDefendantAccountParty: buId: {}, request: \n{}", businessUnitId, request);

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        short buId = Short.parseShort(businessUnitId);

        String postedBy = userState.getBusinessUnitUserForBusinessUnit(buId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse(userState.getUserName());

        if (userState.hasBusinessUnitUserWithPermission(buId,
                FinesPermission.ACCOUNT_MAINTENANCE)) {
            return defendantAccountPartyServiceProxy.replaceDefendantAccountParty(defendantAccountId,
                defendantAccountPartyId, request, ifMatch, businessUnitId, postedBy, userState.getUserName(),
                getBusinessUnitUserIdForBusinessUnit(userState, buId));
        } else {
            throw new PermissionNotAllowedException(buId, FinesPermission.ACCOUNT_MAINTENANCE);
        }
    }

    @Transactional
    public RemoveDefendantAccountPartyResponseDefendantAccount removeDefendantAccountParty(Long defendantAccountId,
        Long defendantAccountPartyId, Short businessUnitId, String ifMatch,
        RemoveDefendantAccountPartyRequestDefendantAccount request) {

        log.debug(":removeDefendantAccountParty: buId: {},  request: \n{}", businessUnitId, request.toPrettyJson());

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        String postedBy = userState.getBusinessUnitUserForBusinessUnit(businessUnitId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse(userState.getUserName());

        if (userState.hasBusinessUnitUserWithPermission(businessUnitId,
            FinesPermission.ACCOUNT_MAINTENANCE)) {
            RemoveDefendantAccountPartyResponseDefendantAccount response = defendantAccountPartyServiceProxy
                .removeDefendantAccountParty(defendantAccountId,
                defendantAccountPartyId, businessUnitId,
                getBusinessUnitUserIdForBusinessUnit(userState, businessUnitId), postedBy, userState.getUserName(),
                ifMatch, request);
            pdplLoggingService.logRemovedParentGuardian(defendantAccountPartyId, request, response, userState);
            return response;
        } else {
            throw new PermissionNotAllowedException(FinesPermission.ACCOUNT_MAINTENANCE);
        }
    }

    private String getBusinessUnitUserIdForBusinessUnit(UserState userState, short buId) {
        return userState.getBusinessUnitUserForBusinessUnit(buId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElse("");
    }
}
