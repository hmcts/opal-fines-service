package uk.gov.hmcts.opal.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.ADD_ACCOUNT_ACTIVITY_NOTES;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.generated.model.NoteCommon.RecordTypeEnum;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.NoteRepository;
import uk.gov.hmcts.opal.service.opal.OpalNotesService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@Sql(scripts = "classpath:db/insertData/insert_into_creditor_account_stale_version.sql",
    executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_creditor_account_stale_version.sql",
    executionPhase = AFTER_TEST_METHOD)
public class CreditorAccountIntegrationTest extends AbstractIntegrationTest {

    private static final short BUSINESS_UNIT_ID = 12463;
    private static final long CREDITOR_ACCOUNT_ID = 99000000124631L;

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired
    private NoteRepository noteRepository;

    @MockitoSpyBean
    private CreditorAccountRepository creditorAccountRepository;

    @MockitoSpyBean
    private OpalNotesService notesService;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void setUpPermissions() {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, ADD_ACCOUNT_ACTIVITY_NOTES);
    }

    @Test
    @JiraStory("PO-12463")
    @JiraEpic("PO-12463")
    void rejectStaleVersion_creditorAccountWithoutSavingNote() throws Exception {
        assertNoNoteCreated();

        addNote("/notes", CREDITOR_ACCOUNT_ID, "2", BUSINESS_UNIT_ID)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/optimistic-locking"))
            .andExpect(jsonPath("$.status").value(HttpStatus.CONFLICT.value()))
            .andExpect(jsonPath("$.retriable").value(false));

        assertNoNoteCreated();
    }

    @Test
    @JiraStory("PO-12463")
    @JiraEpic("PO-12463")
    void incrementsCreditorVersionAndRejectsReusedVersion() throws Exception {
        assertCreditorState(0, 3);

        addNote("/notes", CREDITOR_ACCOUNT_ID, "3", BUSINESS_UNIT_ID)
            .andExpect(status().isCreated())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));
        assertCreditorState(1, 4);

        addNote("/notes", CREDITOR_ACCOUNT_ID, "3", BUSINESS_UNIT_ID)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/optimistic-locking"));
        assertCreditorState(1, 4);

        addNote("/notes", CREDITOR_ACCOUNT_ID, "4", BUSINESS_UNIT_ID)
            .andExpect(status().isCreated())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));
        assertCreditorState(2, 5);
    }

    @Test
    @JiraStory("PO-12463")
    @JiraEpic("PO-12463")
    void rollsBackNoteWhenCreditorIncrementUpdatesNoRows() throws Exception {
        doReturn(0).when(creditorAccountRepository).incrementVersionNumber(CREDITOR_ACCOUNT_ID, 3L);

        addNote("/notes", CREDITOR_ACCOUNT_ID, "3", BUSINESS_UNIT_ID)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/resource-conflict"))
            .andExpect(jsonPath("$.status").value(HttpStatus.CONFLICT.value()));

        verify(creditorAccountRepository).incrementVersionNumber(CREDITOR_ACCOUNT_ID, 3L);
        assertCreditorState(0, 3);
    }

    @Test
    @JiraStory("PO-12463")
    @JiraEpic("PO-12463")
    void rollsBackNoteAndVersionWhenTransactionFailsAfterIncrement() throws Exception {
        String failureReason = "Simulated failure after creditor version increment";
        assertCreditorState(0, 3);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            invocation.callRealMethod();

            // Read the flushed writes from the database before forcing the transaction to roll back.
            entityManager.clear();
            assertCreditorState(1, 4);
            throw new ResourceConflictException("CreditorAccountEntity", CREDITOR_ACCOUNT_ID, failureReason, null);
        }).when(notesService).addNote(any(AddNoteRequestNotes.class), eq("\"3\""), any(UserState.class),
            eq(BUSINESS_UNIT_ID));

        addNote("/notes", CREDITOR_ACCOUNT_ID, "3", BUSINESS_UNIT_ID)
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/resource-conflict"))
            .andExpect(jsonPath("$.conflictReason").value(failureReason));

        verify(creditorAccountRepository).incrementVersionNumber(CREDITOR_ACCOUNT_ID, 3L);
        assertCreditorState(0, 3);
    }

    @Test
    @JiraStory("PO-12463")
    @JiraEpic("PO-12463")
    void rejectsMissingCreditorWithoutSavingNote() throws Exception {
        long missingAccountId = Long.MAX_VALUE;
        assertThat(creditorAccountRepository.existsById(missingAccountId)).isFalse();

        addNote("/notes", missingAccountId, "3", BUSINESS_UNIT_ID)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(noteRepository.countByAssociatedRecordId(String.valueOf(missingAccountId))).isZero();
        assertCreditorState(0, 3);
    }

    private void assertCreditorState(long noteCount, long version) {
        assertThat(noteRepository.countByAssociatedRecordId(String.valueOf(CREDITOR_ACCOUNT_ID)))
            .isEqualTo(noteCount);
        assertThat(creditorAccountRepository.findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber())
            .isEqualTo(version);
    }

    private void assertNoNoteCreated() {
        assertCreditorState(0, 3);
    }

    private ResultActions addNote(String path, long accountId, String version, short businessUnitId) throws Exception {
        AddNoteRequestNotes request = creditorNoteRequest(accountId);

        return mockMvc.perform(post(path)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .header("If-Match", "\"" + version + "\"")
            .header("Business-Unit-Id", businessUnitId)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
        );
    }

    private AddNoteRequestNotes creditorNoteRequest(long accountId) {
        return AddNoteRequestNotes.builder().activityNote(NoteCommon
            .builder()
            .recordType(RecordTypeEnum.CREDITOR_ACCOUNTS)
            .recordId(String.valueOf(accountId))
            .noteType(NoteCommon.NoteTypeEnum.AA)
            .noteText("Creditor account note")
            .build()).build();
    }

}
