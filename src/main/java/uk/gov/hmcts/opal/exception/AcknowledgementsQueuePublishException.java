package uk.gov.hmcts.opal.exception;

public class AcknowledgementsQueuePublishException extends RuntimeException {

    public AcknowledgementsQueuePublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
