package uk.gov.hmcts.opal.service.messaging;

import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.config.AcknowledgementsServiceBusProperties;
import uk.gov.hmcts.opal.exception.AcknowledgementsQueuePublishException;

@Component
@Slf4j(topic = "opal.AcknowledgementsQueuePublisher")
public class AcknowledgementsQueuePublisherImpl implements AcknowledgementsQueuePublisher {

    private final JmsTemplate jmsTemplate;
    private final ObjectMapper objectMapper;
    private final AcknowledgementsServiceBusProperties properties;

    public AcknowledgementsQueuePublisherImpl(
        @Qualifier("acknowledgementsPublisherJmsTemplate") JmsTemplate jmsTemplate,
        ObjectMapper objectMapper, AcknowledgementsServiceBusProperties properties) {
        this.jmsTemplate = jmsTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void publish(List<AcknowledgementsQueueMessage> messages) {
        try {
            List<String> payloads = messages.stream().map(objectMapper::writeValueAsString).toList();
            jmsTemplate.execute(session -> sendBatch(session, payloads), true);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Unable to serialize report queue message", ex);
        } catch (JmsException ex) {
            throw new IllegalStateException("Unable to publish report queue message", ex);
        }
    }

    private Void sendBatch(Session session, List<String> payloads) throws JMSException {
        try (MessageProducer producer = session.createProducer(session.createQueue(properties.getQueueName()))) {
            for (String payload : payloads) {
                producer.send(session.createTextMessage(payload));
            }
            session.commit();
            return null;
        } catch (JMSException e) {
            throw new AcknowledgementsQueuePublishException(
                "Unable to send acknowledgements messages", rollback(session, e));
        }
    }

    private JMSException rollback(Session session, JMSException cause) {
        try {
            session.rollback();
        } catch (JMSException rollbackException) {
            cause.addSuppressed(rollbackException);
        }

        return cause;
    }
}
