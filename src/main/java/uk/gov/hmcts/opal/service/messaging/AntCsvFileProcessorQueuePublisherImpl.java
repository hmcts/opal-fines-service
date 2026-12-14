package uk.gov.hmcts.opal.service.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.config.AntCsvProcessorServiceBusProperties;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage;
import uk.gov.hmcts.opal.exception.AntCsvFileProcessorQueueException;

@Component
@Slf4j(topic = "opal.AntCsvFileProcessorQueuePublisher")
public class AntCsvFileProcessorQueuePublisherImpl implements AntCsvFileProcessorQueuePublisher {

    private final JmsTemplate jmsTemplate;
    private final ObjectMapper objectMapper;
    private final AntCsvProcessorServiceBusProperties properties;
    private final FeatureToggleApi featureToggleApi;

    public AntCsvFileProcessorQueuePublisherImpl(
        @Qualifier("antCsvFileProcessorQueuePublisher") JmsTemplate jmsTemplate,
        ObjectMapper objectMapper, AntCsvProcessorServiceBusProperties properties, FeatureToggleApi featureToggleApi) {
        this.jmsTemplate = jmsTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.featureToggleApi = featureToggleApi;
    }

    @Override
    public void publish(AntCsvFileProcessorQueueMessage message) {
        if (!featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
            throw new FeatureDisabledException(
                "ANT CSV publishing is unavailable because banking interfaces are disabled");
        }

        String payload = toPayload(message);

        try {
            jmsTemplate.convertAndSend(properties.getQueueName(), payload);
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
}
