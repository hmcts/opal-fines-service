package uk.gov.hmcts.opal.service.opal;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.dto.WriteOffCommand;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountRepositoryService;
import uk.gov.hmcts.opal.service.persistence.WriteOffProcedureRepository;

@Service
@RequiredArgsConstructor
public class DefendantAccountWriteOffService {

    private final DefendantAccountRepositoryService accountRepository;
    private final UserStateService userStateService;
    private final WriteOffProcedureRepository procedureRepository;

    @Transactional
    public long writeOff(long accountId, WriteOffCommand command) {
        var userState = userStateService.getUserStateFromSecurityContext();
        var account = accountRepository.findByDefendantAccountId(accountId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "The requested account could not be found."));
        short businessUnitId = account.getBusinessUnit().getBusinessUnitId();

        var businessUnitUser = userState.getDomainBusinessUnitUsers(Domain.FINES)
            .getBusinessUnitUserForBusinessUnit(businessUnitId)
            .filter(user -> user.hasPermission(FinesPermission.WRITE_OFF))
            .orElseThrow(() -> new PermissionNotAllowedException(FinesPermission.WRITE_OFF));

        String postedBy = businessUnitUser.getBusinessUnitUserId();
        String postedByName = userState.getName();
        if (postedBy == null || postedBy.isBlank() || postedByName == null || postedByName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "The write-off could not be completed.");
        }

        if (!procedureRepository.isReasonInCategory(command.reasonCode(), command.category())) {
            throw new InvalidReferenceValidationException("Select a reason in the write-off category.");
        }

        return procedureRepository.createWriteOff(accountId, businessUnitId, postedBy, postedByName, command);
    }
}
