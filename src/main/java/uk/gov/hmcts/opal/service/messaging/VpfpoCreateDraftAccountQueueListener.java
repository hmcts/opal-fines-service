package uk.gov.hmcts.opal.service.messaging;

import jakarta.jms.JMSException;
import jakarta.jms.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.opal.util.QueueUtil;

@Component
@RequiredArgsConstructor
@Slf4j(topic = "opal.VpfpoCreateDraftAccountQueueListener")
@ConditionalOnExpression("${opal.create-draft-account.service-bus.consumer-enabled} == true "
    + "and '${opal.automated-task:}' == ''")
public class VpfpoCreateDraftAccountQueueListener {

    private final VpfpoCreateDraftAccountConsumerService consumer;

    @JmsListener(
        destination = "${opal.create-draft-account.service-bus.queue-name}",
        containerFactory = "opalFinesConsumerConnectionFactory")
    public void onMessage(Message message) throws JMSException {
        consumer.consume(QueueUtil.getMessageAsString(message));
    }
}
