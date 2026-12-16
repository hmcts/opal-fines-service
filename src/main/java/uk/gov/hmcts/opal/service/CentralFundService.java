package uk.gov.hmcts.opal.service;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.CentralFundResponse;
import uk.gov.hmcts.opal.mapper.CentralFundMapper;
import uk.gov.hmcts.opal.repository.CentralFundProjection;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;

@Service
@Slf4j(topic = "opal.CentralFundService")
@RequiredArgsConstructor
public class CentralFundService {

    private final UserStateService userStateService;
    private final CreditorAccountRepository creditorAccountRepository;
    private final CentralFundMapper centralFundMapper;

    @Transactional(readOnly = true)
    public CentralFundResponse getCentralFundByBusinessUnit(Short businessUnitId) {
        log.debug(":getCentralFundByBusinessUnit: businessUnitId={}", businessUnitId);

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();
        if (!userState.anyBusinessUnitUserHasPermission(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS)) {
            throw new PermissionNotAllowedException(PermissionV2.SEARCH_AND_VIEW_ACCOUNTS);
        }

        CentralFundProjection centralFund = creditorAccountRepository
            .findCentralFundByBusinessUnitId(businessUnitId)
            .orElseThrow(() -> new EntityNotFoundException(
                "Central fund not found for business unit: " + businessUnitId
            ));

        return centralFundMapper.toCentralFundResponse(centralFund);
    }

}
