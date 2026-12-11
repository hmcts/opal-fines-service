package uk.gov.hmcts.opal.service.messaging;

import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage;

public interface AntCsvFileProcessorQueuePublisher {

    void publish(AntCsvFileProcessorQueueMessage message);
}
