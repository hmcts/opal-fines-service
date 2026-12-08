package uk.gov.hmcts.opal.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.ADD_ACCOUNT_ACTIVITY_NOTES;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.generated.model.NoteCommon.RecordTypeEnum;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.NoteRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles({"integration", "opal"})
@Sql(scripts = "classpath:db/insertData/insert_into_creditor_account_stale_version.sql",
    executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_creditor_account_stale_version.sql",
    executionPhase = AFTER_TEST_CLASS)
public class CreditorAccountIntegrationTest extends AbstractIntegrationTest {

    private static final short BUSINESS_UNIT_ID = 12463;
    private static final long CREDITOR_ACCOUNT_ID = 99000000124631L;

    @Autowired
    private NoteRepository noteRepository;

    @Autowired
    private CreditorAccountRepository creditorAccountRepository;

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

    private void assertNoNoteCreated() {
        assertThat(noteRepository.countByAssociatedRecordId(String.valueOf(CREDITOR_ACCOUNT_ID))).isZero();
        assertThat(creditorAccountRepository.findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber())
            .isEqualTo(3L);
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
