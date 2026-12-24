package uk.gov.hmcts.opal.service.legacy;

import static uk.gov.hmcts.opal.util.VersionUtils.extractBigInteger;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.RecordType;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyAddNoteRequest;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyAddNoteResponse;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyNote;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.service.iface.NotesServiceInterface;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.LegacyNotesService")
public class LegacyNotesService implements NotesServiceInterface {

    private static final String ADD_NOTE = "addNote";
    private static final String ACCOUNT_NOT_FOUND_ERROR_CODE = "-20013";
    private static final String VERSION_CONFLICT_ERROR_CODE = "-20015";
    private final GatewayService gatewayService;

    @Override
    public String addNote(AddNoteRequestNotes request, String ifMatch, UserState user, Short businessUnitId) {
        log.info(":LegacyAddNote");
        LegacyAddNoteRequest legacyRequest = createRequest(request, ifMatch, user, businessUnitId);
        log.debug(":LegacyAddNote: request metadata: businessUnitId={}, businessUnitUserId={}",
            legacyRequest.getBusinessUnitId(), legacyRequest.getBusinessUnitUserId());

        GatewayService.Response<LegacyAddNoteResponse> response = gatewayService.postToGateway(
            ADD_NOTE,
            LegacyAddNoteResponse.class,
            legacyRequest,
            null
        );

        validateGatewayResponse(response, legacyRequest.getActivityNote());

        return request.getActivityNote().getRecordId();
    }

    private String getBusinessUnitUserId(UserState user, Short businessUnitId, FinesPermission permission) {
        return user.getBusinessUnitUserForBusinessUnit(businessUnitId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElseThrow(() -> new PermissionNotAllowedException(
                businessUnitId, permission));
    }

    private void validateGatewayResponse(GatewayService.Response<LegacyAddNoteResponse> response, LegacyNote note) {
        LegacyAddNoteResponse entity = response.responseEntity;
        ErrorResponse error = entity == null ? null : entity.getErrorResponse();
        if (error != null) {
            if (note.getRecordType() == RecordType.DEFENDANT_ACCOUNTS) {
                String errorCode = error.getErrorCode();
                if (ACCOUNT_NOT_FOUND_ERROR_CODE.equals(errorCode)) {
                    throw new EntityNotFoundException("Defendant account not found");
                }
                if (VERSION_CONFLICT_ERROR_CODE.equals(errorCode)) {
                    throw new ObjectOptimisticLockingFailureException(
                        DefendantAccountEntity.class, note.getRecordId(), "Account state has changed", null);
                }
            }
            log.error(":LegacyAddNote: Legacy Gateway error response: {}", error);
            throw new IllegalArgumentException(legacyFailureMessage(error));
        }

        if (response.isError()) {
            handleGatewayError(response);
        } else if (response.isSuccessful()) {
            log.info(":LegacyAddNote: Legacy Gateway response: Success.");
        } else {
            throw new IllegalArgumentException("Legacy gateway response missing status");
        }
    }

    private void handleGatewayError(GatewayService.Response<LegacyAddNoteResponse> response) {
        log.error(":LegacyAddNote: Legacy Gateway response: HTTP Response Code: {}", response.code);

        if (response.isException()) {
            log.error(":LegacyAddNote:", response.exception);
            throw new IllegalArgumentException("Legacy gateway exception", response.exception);
        }

        if (response.isLegacyFailure()) {
            log.error(":LegacyAddNote: Legacy Gateway: body: \n{}", response.body);
            LegacyAddNoteResponse responseEntity = response.responseEntity;
            if (responseEntity != null) {
                log.error(":LegacyAddNote: Legacy Gateway: entity: \n{}", responseEntity.toXml());
            }
            throw new IllegalArgumentException("Legacy gateway returned failure");
        }

        throw new IllegalArgumentException("Legacy gateway error: " + response.code);
    }

    private LegacyAddNoteRequest createRequest(AddNoteRequestNotes request, String version, UserState user,
                                               Short businessUnitId) {

        LegacyNote note = LegacyNote.builder().noteText(request.getActivityNote().getNoteText())
            .noteType(request.getActivityNote().getNoteType().getValue())
            .recordType(RecordType.valueOf(request.getActivityNote().getRecordType().name()))
            .recordId(request.getActivityNote().getRecordId()).build();

        FinesPermission permission =
            request.getActivityNote().getRecordType() == NoteCommon.RecordTypeEnum.SUSPENSE_ITEMS
            ? FinesPermission.MANAGE_SUSPENSE_ITEMS : FinesPermission.ADD_ACCOUNT_ACTIVITY_NOTES;
        return LegacyAddNoteRequest.builder().businessUnitId(businessUnitId.toString())
            .businessUnitUserId(getBusinessUnitUserId(user, businessUnitId, permission))
            .version(extractBigInteger(version)).activityNote(note).build();
    }

    private String legacyFailureMessage(ErrorResponse errorResponse) {
        String errorCode = errorResponse.getErrorCode();
        String errorMessage = errorResponse.getErrorMessage();
        if (errorCode == null || errorCode.isBlank()) {
            return "Legacy gateway returned failure: " + errorMessage;
        }
        if (errorMessage == null || errorMessage.isBlank()) {
            return "Legacy gateway returned failure: " + errorCode;
        }
        return "Legacy gateway returned failure: " + errorCode + " " + errorMessage;
    }
}
