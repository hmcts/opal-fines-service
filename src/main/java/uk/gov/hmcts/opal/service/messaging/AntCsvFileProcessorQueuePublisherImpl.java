package uk.gov.hmcts.opal.service.messaging;

import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.config.AntCsvProcessorServiceBusProperties;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage;
import uk.gov.hmcts.opal.exception.AntCsvFileProcessorQueueException;

@Component
@Slf4j(topic = "opal.AntCsvFileProcessorQueuePublisher")
@RequiredArgsConstructor
public class AntCsvFileProcessorQueuePublisherImpl implements AntCsvFileProcessorQueuePublisher {

    @Qualifier("antCsvFileProcessorQueuePublisher")
    private final JmsTemplate jmsTemplate;
    private final ObjectMapper objectMapper;
    private final AntCsvProcessorServiceBusProperties properties;

    @Override
    public void publish(AntCsvFileProcessorQueueMessage message) {
        String payload = toPayload(message);

        try {
            jmsTemplate.execute(session -> sendMessage(session, payload), true);
        } catch (JmsException e) {
            throw new AntCsvFileProcessorQueueException("Unable to publish ant csv file processor message", e);
        }

        log.info("Published ant csv file processor message");
    }

    private String toPayload(AntCsvFileProcessorQueueMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (JacksonException e) {
            throw new IllegalStateException("Unable to serialise ant csv file processor queue message", e);
        }
    }

    private Void sendMessage(Session session, String payload) throws JmsException {
        try {
            try (MessageProducer producer = session.createProducer(session.createQueue(properties.getQueueName()))) {
                producer.send(session.createTextMessage(payload));
            }

            session.commit();
            return null;
        } catch (JMSException e) {
            rollback(session, e);
            throw new AntCsvFileProcessorQueueException("Unable to send ant csv file processor message", e);
        }
    }

    private void rollback(Session session, JMSException cause) {
        try {
            session.rollback();
        } catch (JMSException rollbackException) {
            cause.addSuppressed(rollbackException);
        }
    }
}
