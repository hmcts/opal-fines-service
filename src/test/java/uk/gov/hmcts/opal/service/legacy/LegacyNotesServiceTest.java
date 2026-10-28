package uk.gov.hmcts.opal.service.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigInteger;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uk.gov.hmcts.opal.common.legacy.model.ErrorResponse;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.RecordType;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyAddNoteRequest;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyAddNoteResponse;
import uk.gov.hmcts.opal.dto.legacy.search.LegacyNote;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;

@ExtendWith(MockitoExtension.class)
class LegacyNotesServiceTest {

    private static final String LEGACY_VERSION = "835509468493002959816526022013198014020000027379";

    @Mock private GatewayService gatewayService;
    @Mock private UserStateV2 user;

    @InjectMocks private LegacyNotesService service;

    @ParameterizedTest
    @EnumSource(value = NoteCommon.RecordTypeEnum.class,
        names = {"DEFENDANT_ACCOUNTS", "CREDITOR_ACCOUNTS", "SUSPENSE_ITEMS"})
    void addNote_success_returnsRecordId_andBuildsRequest(NoteCommon.RecordTypeEnum recordType) {

        LegacyAddNoteResponse entity = legacyRespWithNote("77", "hello");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        // Only stub what is actually called on the success path:
        when(resp.isSuccessful()).thenReturn(true);
        // (isError() remains default false)

        ArgumentCaptor<LegacyAddNoteRequest> reqCap = ArgumentCaptor.forClass(LegacyAddNoteRequest.class);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            eq("addNote"),
            eq(LegacyAddNoteResponse.class),
            reqCap.capture(),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("77", "hello");
        req.getActivityNote().setRecordType(recordType);
        givenBusinessUnitUser((short) 1, "L001JG");

        String id = service.addNote(req, "1", user, (short) 1);
        assertEquals("77", id);

        LegacyAddNoteRequest sent = reqCap.getValue();
        assertEquals("1", sent.getBusinessUnitId());
        assertEquals("L001JG", sent.getBusinessUnitUserId());
        assertEquals(BigInteger.valueOf(1L), sent.getVersion());

        LegacyNote sentNote = sent.getActivityNote();
        assertNotNull(sentNote);
        assertEquals("77", sentNote.getRecordId());
        assertEquals("hello", sentNote.getNoteText());
        assertEquals("AA", sentNote.getNoteType());
        assertEquals(RecordType.valueOf(recordType.name()), sentNote.getRecordType());

        verify(gatewayService).postToGateway(
            eq("addNote"),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        );
        verifyNoMoreInteractions(gatewayService);
    }

    @Test
    void addNote_success_acceptsQuotedLegacyETag() {

        LegacyAddNoteResponse entity = legacyRespWithNote("770000004141", "hello");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isSuccessful()).thenReturn(true);

        ArgumentCaptor<LegacyAddNoteRequest> reqCap = ArgumentCaptor.forClass(LegacyAddNoteRequest.class);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            eq("addNote"),
            eq(LegacyAddNoteResponse.class),
            reqCap.capture(),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "hello");
        givenBusinessUnitUser((short) 77, "L077JG");

        String id = service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77);

        assertEquals("770000004141", id);
        assertEquals(new BigInteger(LEGACY_VERSION), reqCap.getValue().getVersion());
        assertEquals("77", reqCap.getValue().getBusinessUnitId());
        assertEquals("L077JG", reqCap.getValue().getBusinessUnitUserId());
    }

    @Test
    void addNote_successWithoutFetchedNote_returnsRequestRecordId() {

        LegacyAddNoteResponse entity = LegacyAddNoteResponse.builder()
            .version(BigInteger.valueOf(1L))
            .build();

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isSuccessful()).thenReturn(true);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "hello");
        givenBusinessUnitUser((short) 77, "L077JG");

        String id = service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77);

        assertEquals("770000004141", id);
    }

    @Test
    void addNote_successWithoutResponseEntity_returnsRequestRecordId() {

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        when(resp.isSuccessful()).thenReturn(true);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "hello");
        givenBusinessUnitUser((short) 77, "L077JG");

        String id = service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77);

        assertEquals("770000004141", id);
    }

    @Test
    void addNote_success_buildsLegacySchemaCompliantJson() throws Exception {

        LegacyAddNoteResponse entity = legacyRespWithNote("770000004141", "hello");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isSuccessful()).thenReturn(true);

        ArgumentCaptor<LegacyAddNoteRequest> reqCap = ArgumentCaptor.forClass(LegacyAddNoteRequest.class);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            eq("addNote"),
            eq(LegacyAddNoteResponse.class),
            reqCap.capture(),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "hello");
        givenBusinessUnitUser((short) 77, "L077JG");

        service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77);

        String json = ToJsonString.getObjectMapper().writeValueAsString(reqCap.getValue());

        assertFalse(json.contains("businessUnitId"));
        assertFalse(json.contains("businessUnitUserId"));
        assertFalse(json.contains("activityNote"));
        assertEquals(
            Set.of(),
            new JsonSchemaValidationService().validate(json, "legacy/addNoteLegacyRequest.json")
        );
    }

    @Test
    void addNote_errorWithException_throwsLegacyGatewayException() {

        LegacyAddNoteResponse entity = legacyRespWithNote("77", "boom");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isError()).thenReturn(true);
        when(resp.isException()).thenReturn(true);
        // (no stubs for isLegacyFailure/isSuccessful — not called on this path)

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("77", "boom");
        givenBusinessUnitUser((short) 5, "L005JG");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.addNote(req, "1", user, (short) 5)
        );
        assertEquals("Legacy gateway exception", exception.getMessage());

        verify(gatewayService).postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        );
        verifyNoMoreInteractions(gatewayService);
    }

    @Test
    void addNote_errorLegacyFailure_throwsLegacyGatewayFailure() {

        LegacyAddNoteResponse entity = legacyRespWithNote("77", "world");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isError()).thenReturn(true);
        when(resp.isException()).thenReturn(false);
        when(resp.isLegacyFailure()).thenReturn(true);
        // (no stub for isSuccessful — not called on this path)

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("77", "world");
        givenBusinessUnitUser((short) 9, "L009JG");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.addNote(req, "1", user, (short) 9)
        );
        assertEquals("Legacy gateway returned failure", exception.getMessage());

        verify(gatewayService).postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        );
        verifyNoMoreInteractions(gatewayService);
    }

    @Test
    void addNote_errorGeneric_throwsLegacyGatewayError() {

        LegacyAddNoteResponse entity = legacyRespWithNote("77", "meh");

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);
        when(resp.isError()).thenReturn(true);
        when(resp.isException()).thenReturn(false);
        when(resp.isLegacyFailure()).thenReturn(false);
        // (no stub for isSuccessful — not called)

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("77", "meh");
        givenBusinessUnitUser((short) 3, "L003JG");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.addNote(req, "7", user, (short) 3)
        );
        assertEquals("Legacy gateway error: null", exception.getMessage());

        verify(gatewayService).postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        );
        verifyNoMoreInteractions(gatewayService);
    }

    @Test
    void addNote_successWithErrorResponse_throwsLegacyGatewayFailure() {

        LegacyAddNoteResponse entity = LegacyAddNoteResponse.builder()
            .errorResponse(ErrorResponse.builder()
                .errorCode("-20001")
                .errorMessage("User not found")
                .build())
            .build();

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "test");
        givenBusinessUnitUser((short) 77, "L077JG");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77)
        );

        assertEquals("Legacy gateway returned failure: -20001 User not found", exception.getMessage());
    }

    @Test
    void addNote_errorResponseOnErrorPath_includesLegacyErrorDetails() {

        LegacyAddNoteResponse entity = LegacyAddNoteResponse.builder()
            .errorResponse(ErrorResponse.builder()
                .errorCode("-20001")
                .errorMessage("User not found")
                .build())
            .build();

        @SuppressWarnings("unchecked")
        GatewayService.Response<LegacyAddNoteResponse> resp = mock(GatewayService.Response.class);
        ReflectionTestUtils.setField(resp, "responseEntity", entity);

        when(gatewayService.<LegacyAddNoteResponse>postToGateway(
            anyString(),
            eq(LegacyAddNoteResponse.class),
            any(LegacyAddNoteRequest.class),
            isNull(String.class)
        )).thenReturn(resp);

        AddNoteRequestNotes req = addReq("770000004141", "test");
        givenBusinessUnitUser((short) 77, "L077JG");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77)
        );

        assertEquals("Legacy gateway returned failure: -20001 User not found", exception.getMessage());
    }

    @Test
    void addNote_missingBusinessUnitUserId_throwsForbiddenBeforeGateway() {

        AddNoteRequestNotes req = addReq("770000004141", "test");
        when(user.getBusinessUnitUserForBusinessUnit((short) 77)).thenReturn(Optional.empty());

        assertThrows(
            PermissionNotAllowedException.class,
            () -> service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77)
        );

        verifyNoInteractions(gatewayService);
    }

    @Test
    void addNote_blankBusinessUnitUserId_throwsForbiddenBeforeGateway() {

        AddNoteRequestNotes req = addReq("770000004141", "test");
        givenBusinessUnitUser((short) 77, " ");

        assertThrows(
            PermissionNotAllowedException.class,
            () -> service.addNote(req, '"' + LEGACY_VERSION + '"', user, (short) 77)
        );

        verifyNoInteractions(gatewayService);
    }

    // ---------- helpers ----------

    private void givenBusinessUnitUser(short businessUnitId, String businessUnitUserId) {
        BusinessUnitUserV2 businessUnitUser = BusinessUnitUserV2.builder()
            .businessUnitUserId(businessUnitUserId)
            .build();
        when(user.getBusinessUnitUserForBusinessUnit(businessUnitId)).thenReturn(Optional.of(businessUnitUser));
    }

    private static AddNoteRequestNotes addReq(String recordId, String text) {
        NoteCommon note = NoteCommon.builder()
            .recordId(recordId)
            .recordType(NoteCommon.RecordTypeEnum.DEFENDANT_ACCOUNTS)
            .noteText(text)
            .noteType(NoteCommon.NoteTypeEnum.AA)
            .build();
        return AddNoteRequestNotes.builder().activityNote(note).build();
    }

    private static LegacyAddNoteResponse legacyRespWithNote(String recordId, String text) {
        LegacyAddNoteResponse resp = new LegacyAddNoteResponse();
        LegacyNote ln = LegacyNote.builder()
            .recordId(recordId)
            .recordType(RecordType.DEFENDANT_ACCOUNTS)
            .noteText(text)
            .noteType("AA")
            .build();
        try {
            resp.setNote(ln); // if you have a setter
        } catch (Throwable ignore) {
            ReflectionTestUtils.setField(resp, "note", ln); // fallback
        }
        return resp;
    }
}
