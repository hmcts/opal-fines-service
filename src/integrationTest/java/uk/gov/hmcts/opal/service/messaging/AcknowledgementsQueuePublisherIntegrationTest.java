package uk.gov.hmcts.opal.service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageProducer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.core.SessionCallback;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.config.AcknowledgementsServiceBusProperties;
import uk.gov.hmcts.opal.exception.AcknowledgementsQueuePublishException;
import uk.gov.hmcts.opal.service.messaging.AcknowledgementsQueueMessage.Status;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@DisplayName("Acknowledgements Queue Publisher Impl Integration Test")
public class AcknowledgementsQueuePublisherIntegrationTest extends AbstractIntegrationTest {

    private static final List<AcknowledgementsQueueMessage> MESSAGES = List.of(
        new AcknowledgementsQueueMessage(1L, 2L, Status.PUBLISHED),
        new AcknowledgementsQueueMessage(2L, null, Status.PUBLISHING_FAILED),
        new AcknowledgementsQueueMessage(3L, 4L, Status.PUBLISHED)
    );

    @Autowired
    private AcknowledgementsQueuePublisherImpl publisher;

    @Autowired
    private AcknowledgementsServiceBusProperties properties;

    @MockitoSpyBean(name = "acknowledgementsPublisherJmsTemplate")
    private JmsTemplate jmsTemplate;

    private Session jmsSession;
    private Queue jmsQueue;
    private MessageProducer jmsProducer;

    @Test
    @JiraStory("PO-10663")
    @JiraEpic("PO-7462")
    @DisplayName("AC1 - Publishes every draft account ID and commits pending statuses")
    void publish_sendsAllIdsAndCommitsPendingStatuses() throws JMSException {
        stubJms();


        publisher.publish(MESSAGES);

        assertSendAttempts(MESSAGES);

        verify(jmsTemplate).execute(any(), eq(true));
        verify(jmsSession).createQueue(properties.getQueueName());
        verify(jmsSession).createProducer(jmsQueue);
        verify(jmsSession).commit();
        verify(jmsSession, never()).rollback();
        verify(jmsProducer).close();
    }

    @Test
    @JiraStory("PO-10663")
    @JiraEpic("PO-7462")
    @DisplayName("AC2 - A send failure rolls back the batch and all status updates")
    void publish_sendFailureRollsBackBatchAndStatusUpdates() throws JMSException {
        stubJms();

        JMSException sendFailure = new JMSException("Second send failed");
        doNothing().doThrow(sendFailure).when(jmsProducer).send(any(Message.class));

        AcknowledgementsQueuePublishException exception = assertThrows(AcknowledgementsQueuePublishException.class,
            () -> publisher.publish(MESSAGES));

        assertSame(sendFailure, exception.getCause());
        assertSendAttempts(MESSAGES.subList(0, 2));

        verify(jmsTemplate).execute(any(), eq(true));
        verify(jmsSession, times(2)).createTextMessage(anyString());
        verify(jmsSession).rollback();
        verify(jmsSession, never()).commit();
        verify(jmsProducer).close();
    }

    private void assertSendAttempts(List<AcknowledgementsQueueMessage> queuedMessages) throws JMSException {
        ArgumentCaptor<TextMessage> messages = ArgumentCaptor.forClass(TextMessage.class);

        verify(jmsProducer, times(queuedMessages.size())).send(messages.capture());

        for (int i = 0; i < queuedMessages.size(); i++) {
            AcknowledgementsQueueMessage message = queuedMessages.get(i);
            if (message.status() == Status.PUBLISHED) {
                assertEquals(
                    "{\"vpfpo_registration_id\":" + message.registrationId() + ","
                        + "\"defendant_account_id\":" + message.defendant_account_id() + ","
                        + "\"status\":\"" + message.status() + "\"}",
                    messages.getAllValues().get(i).getText());
            } else {
                assertEquals(
                    "{\"vpfpo_registration_id\":" + message.registrationId() + ","
                        + "\"status\":\"" + message.status() + "\"}",
                    messages.getAllValues().get(i).getText());
            }
        }
    }

    private void stubJms() throws JMSException {
        jmsSession = mock(Session.class);
        jmsQueue = mock(Queue.class);
        jmsProducer = mock(MessageProducer.class);

        doAnswer(invocation -> {
            SessionCallback<Void> callback = invocation.getArgument(0);
            return callback.doInJms(jmsSession);
        }).when(jmsTemplate).<Void>execute(any(), eq(true));

        when(jmsSession.createQueue(properties.getQueueName())).thenReturn(jmsQueue);
        when(jmsSession.createProducer(jmsQueue)).thenReturn(jmsProducer);
        when(jmsSession.createTextMessage(anyString())).thenAnswer(invocation -> {
            TextMessage message = mock(TextMessage.class);
            when(message.getText()).thenReturn(invocation.getArgument(0));
            return message;
        });
    }
}
