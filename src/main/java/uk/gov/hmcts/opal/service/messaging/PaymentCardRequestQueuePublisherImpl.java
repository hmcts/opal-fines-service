package uk.gov.hmcts.opal.service.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.dto.PaymentCardRequest;
import uk.gov.hmcts.opal.exception.InterfaceJobQueueException;
import tools.jackson.core.JacksonException;


@Component
@Slf4j(topic = "opal.PaymentCardRequestQueuePublisherImpl")
public class PaymentCardRequestQueuePublisherImpl implements PaymentCardRequestQueuePublisher {

    private final JmsTemplate jmsTemplate;
    private final ObjectMapper objectMapper;
    private final String paymentCardQueueName;
    private final FeatureToggleApi featureToggleApi;

    public PaymentCardRequestQueuePublisherImpl(@Qualifier("interfaceJobPublisherJmsTemplate") JmsTemplate jmsTemplate,
        ObjectMapper objectMapper,
        FeatureToggleApi featureToggleApi,
        @Value("${opal.payment-card-requests.service-bus.queue-name}") String paymentCardQueueName) {
        this.jmsTemplate = jmsTemplate;
        this.objectMapper = objectMapper;
        this.paymentCardQueueName = paymentCardQueueName;
        this.featureToggleApi = featureToggleApi;
    }

    public void publish(PaymentCardRequest paymentCardRequest) {

        if (!featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
            log.debug("Skipping payment card request because banking interfaces are disabled.");
            return;
        }

        try {
            String payLoad = objectMapper.writeValueAsString(paymentCardRequest);
            jmsTemplate.convertAndSend(this.paymentCardQueueName, payLoad);
            log.info("Published PaymentCardRequest job message");
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Unable to serialize payment card request", e);
        } catch (JmsException e) {
            throw new InterfaceJobQueueException("Unable to publish payment card request message", e);
        }
    }
}
