package uk.gov.hmcts.opal.entity.document;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.stream.Stream;

public enum DocumentEntityStatus {
    NEW("New"),
    PAYLOAD_GENERATED("Payload Generated"),
    PAYLOAD_GENERATION_FAILED("Payload Generation Failed"),
    RENDERING_FAILED("Rendering Failed"),
    READY("Ready"),
    DOWNLOADED("Downloaded"),
    PROCESSING_DOWNLOAD_REQUEST("Processing Download Request"),
    READY_FOR_BULK_PRINT("Ready for Bulk Print"),
    SENT_TO_BULK_PRINT("Sent to Bulk Print");

    private final String label;

    DocumentEntityStatus(String label) {
        this.label = label;
    }

    @JsonValue
    public String getLabel() {
        return label;
    }

    public static DocumentEntityStatus getByLabel(String label) {
        return Stream.of(DocumentEntityStatus.values())
            .filter(v -> v.getLabel().equals(label))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown DocumentEntityStatus: " + label));
    }
}
