package uk.gov.hmcts.opal.service.messaging;

import uk.gov.hmcts.opal.dto.PaymentCardRequest;

public interface PaymentCardRequestQueuePublisher {
    void publish(PaymentCardRequest paymentCardRequest);
}
