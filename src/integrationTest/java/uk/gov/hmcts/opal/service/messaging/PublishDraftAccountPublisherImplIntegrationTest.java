package uk.gov.hmcts.opal.service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;

import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.TextMessage;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.config.PublishDraftAccountsServiceBusProperties;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.exception.PublishDraftAccountQueueException;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.gov.hmcts.opal.testsupport.TransactionalJmsFixture;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@Sql(scripts = "classpath:db/insertData/insert_into_draft_accounts.sql",
    executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_draft_accounts.sql",
    executionPhase = AFTER_TEST_METHOD)
@DisplayName("Publish Draft Account Publisher Impl Integration Test")
public class PublishDraftAccountPublisherImplIntegrationTest extends AbstractIntegrationTest
    implements Release1CEnabled {

    private static final List<Long> DRAFT_ACCOUNT_IDS = List.of(1L, 2L, 3L);

    @Autowired
    private DraftAccountRepository repository;

    @Autowired
    private PublishDraftAccountPublisherImpl publisher;

    @Autowired
    private PublishDraftAccountsServiceBusProperties properties;

    private TransactionalJmsFixture jms;

    @Test
    @JiraStory("PO-10663")
    @JiraEpic("PO-7462")
    @DisplayName("AC1 - Publishes every draft account ID and commits pending statuses")
    void publish_sendsAllIdsAndCommitsPendingStatuses() throws JMSException {
        jms = new TransactionalJmsFixture(transactionalPublisherJmsTemplate, properties.getQueueName());

        List<DraftAccountEntity> originalAccounts = repository.findAllById(DRAFT_ACCOUNT_IDS);
        assertEquals(3, originalAccounts.size());

        publisher.publish(DRAFT_ACCOUNT_IDS);

        assertSendAttempts(DRAFT_ACCOUNT_IDS);
        assertPendingStatuses(originalAccounts);

        verify(transactionalPublisherJmsTemplate).execute(any(), eq(true));
        verify(jms.session()).createQueue(properties.getQueueName());
        verify(jms.session()).createProducer(jms.queue());
        verify(jms.session()).commit();
        verify(jms.session(), never()).rollback();
        verify(jms.producer()).close();
    }

    @Test
    @JiraStory("PO-10663")
    @JiraEpic("PO-7462")
    @DisplayName("AC2 - A send failure rolls back the batch and all status updates")
    void publish_sendFailureRollsBackBatchAndStatusUpdates() throws JMSException {
        jms = new TransactionalJmsFixture(transactionalPublisherJmsTemplate, properties.getQueueName());

        JMSException sendFailure = new JMSException("Second send failed");
        doNothing().doThrow(sendFailure).when(jms.producer()).send(any(Message.class));

        List<DraftAccountEntity> originalAccounts = repository.findAllById(DRAFT_ACCOUNT_IDS);
        assertEquals(3, originalAccounts.size());

        PublishDraftAccountQueueException exception = assertThrows(PublishDraftAccountQueueException.class,
            () -> publisher.publish(DRAFT_ACCOUNT_IDS));

        assertSame(sendFailure, exception.getCause());
        assertSendAttempts(DRAFT_ACCOUNT_IDS.subList(0, 2));

        verify(transactionalPublisherJmsTemplate).execute(any(), eq(true));
        verify(jms.session(), times(2)).createTextMessage(anyString());
        verify(jms.session()).rollback();
        verify(jms.session(), never()).commit();
        verify(jms.producer()).close();

        assertAccountStateUnchanged(originalAccounts);
    }

    private void assertSendAttempts(List<Long> expectedIds) throws JMSException {
        ArgumentCaptor<TextMessage> messages = ArgumentCaptor.forClass(TextMessage.class);

        verify(jms.producer(), times(expectedIds.size())).send(messages.capture());

        for (int i = 0; i < expectedIds.size(); i++) {
            assertEquals("{\"draft_account_id\":" + expectedIds.get(i) + "}", messages.getAllValues().get(i).getText());
        }
    }

    private void assertPendingStatuses(List<DraftAccountEntity> originals) {
        for (DraftAccountEntity original : originals) {
            DraftAccountEntity updated = repository.findById(original.getDraftAccountId()).orElseThrow();

            assertEquals(DraftAccountStatus.PUBLISHING_PENDING, updated.getAccountStatus());
            assertTrue(updated.getAccountStatusDate().isAfter(original.getAccountStatusDate()));
            assertEquals(original.getVersionNumber() + 1, updated.getVersionNumber());
        }
    }

    private void assertAccountStateUnchanged(List<DraftAccountEntity> originals) {
        for (DraftAccountEntity original : originals) {
            DraftAccountEntity unchanged = repository.findById(original.getDraftAccountId()).orElseThrow();

            assertEquals(original.getAccountStatus(), unchanged.getAccountStatus());
            assertEquals(original.getAccountStatusDate(), unchanged.getAccountStatusDate());
            assertEquals(original.getVersionNumber(), unchanged.getVersionNumber());
            assertEquals(original.getStatusMessage(), unchanged.getStatusMessage());
        }
    }

}
