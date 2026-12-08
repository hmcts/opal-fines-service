package uk.gov.hmcts.opal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.service.proxy.NotesProxy;

@Service
@Slf4j(topic = "opal.NotesService")
@RequiredArgsConstructor
public class NotesService {

    private final NotesProxy notesProxy;
    private final UserStateService userStateService;

    public String addNote(AddNoteRequestNotes request, String ifMatch, Short businessUnitId) {
        log.debug(":addNote:");

        UserStateV2 userState = userStateService.getUserStateFromSecurityContext();

        PermissionV2 permission =
            request.getActivityNote().getRecordType() == NoteCommon.RecordTypeEnum.SUSPENSE_ITEMS
            ? PermissionV2.MANAGE_SUSPENSE_ITEMS : PermissionV2.ADD_ACCOUNT_ACTIVITY_NOTES;
        if (!userState.hasBusinessUnitUserWithPermission(businessUnitId, permission)) {
            throw new PermissionNotAllowedException(businessUnitId, permission);
        }

        return notesProxy.addNote(request, ifMatch, userState, businessUnitId);
    }
}
