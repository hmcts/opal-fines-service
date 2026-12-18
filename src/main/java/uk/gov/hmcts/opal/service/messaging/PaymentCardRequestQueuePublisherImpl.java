package uk.gov.hmcts.opal.service.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.config.PaymentCardServiceBusProperties;
import uk.gov.hmcts.opal.dto.PaymentCardRequest;
import uk.gov.hmcts.opal.exception.InterfaceJobQueueException;
import tools.jackson.core.JacksonException;

@Component
@Slf4j(topic = "opal.PaymentCardRequestQueuePublisherImpl")
public class PaymentCardRequestQueuePublisherImpl implements PaymentCardRequestQueuePublisher {

    private final JmsTemplate jmsTemplate;
    private final ObjectMapper objectMapper;
    private final FeatureToggleApi featureToggleApi;
    private final PaymentCardServiceBusProperties properties;

    public PaymentCardRequestQueuePublisherImpl(
        @Qualifier("paymentCardRequestPublisherJmsTemplate") JmsTemplate jmsTemplate,
        ObjectMapper objectMapper,
        FeatureToggleApi featureToggleApi,
        PaymentCardServiceBusProperties properties) {

        this.jmsTemplate = jmsTemplate;
        this.objectMapper = objectMapper;
        this.featureToggleApi = featureToggleApi;
        this.properties = properties;
    }

    public void publish(PaymentCardRequest paymentCardRequest) {

        if (!featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
            throw new FeatureDisabledException(
                "Payment card request processing unavailable because banking interfaces are disabled");
        }

        try {
            String payLoad = objectMapper.writeValueAsString(paymentCardRequest);
            jmsTemplate.convertAndSend(this.properties.getQueueName(), payLoad);
            log.info("Published PaymentCardRequest job message");
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Unable to serialize payment card request", e);
        } catch (JmsException e) {
            throw new InterfaceJobQueueException("Unable to publish payment card request message", e);
        }
    }
}
