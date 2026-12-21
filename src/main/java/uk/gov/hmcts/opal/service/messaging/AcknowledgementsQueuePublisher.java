package uk.gov.hmcts.opal.service.messaging;

import java.util.List;

public interface AcknowledgementsQueuePublisher {

    void publish(List<AcknowledgementsQueueMessage> messages);
}
