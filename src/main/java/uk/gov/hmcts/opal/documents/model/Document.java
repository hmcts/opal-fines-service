package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Document {

    @JsonProperty("generated_date")
    private LocalDateTime generatedDate;

    @JsonProperty("downloaded_date")
    private LocalDateTime downloadedDate;
}
