package uk.gov.hmcts.opal.testsupport;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.core.SessionCallback;

/** Provides an isolated JMS session for transaction and failure-path integration tests. */
public final class TransactionalJmsFixture {
    private final Session session = mock(Session.class);
    private final Queue queue = mock(Queue.class);
    private final MessageProducer producer = mock(MessageProducer.class);

    public TransactionalJmsFixture(JmsTemplate template, String queueName) throws JMSException {
        doAnswer(invocation -> {
            SessionCallback<Void> callback = invocation.getArgument(0);
            return callback.doInJms(session);
        }).when(template).<Void>execute(any(), eq(true));
        when(session.createQueue(queueName)).thenReturn(queue);
        when(session.createProducer(queue)).thenReturn(producer);
        when(session.createTextMessage(anyString())).thenAnswer(invocation -> {
            TextMessage message = mock(TextMessage.class);
            when(message.getText()).thenReturn(invocation.getArgument(0));
            return message;
        });
    }

    public Session session() {
        return session;
    }

    public Queue queue() {
        return queue;
    }

    public MessageProducer producer() {
        return producer;
    }
}
