package uk.gov.hmcts.opal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(SnakeCaseStrategy.class)
public class AntCsvFileProcessorQueueMessage {

    @Value("${opal.common.domain}")
    private String domain;

    @JsonProperty("fines_interface_job_id")
    private Long finesInterfaceJobId;

    @JsonProperty("business_unit_id")
    private Long businessUnitId;

    @JsonProperty("alternate_payment_references")
    private List<AprRecords> alternatePaymentReferences;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(SnakeCaseStrategy.class)
    public static class AprRecords {
        @JsonProperty("accounting_division")
        private String accountingDivision;

        @JsonProperty("child_account_or_apr")
        private String childAccountOrApr;

        @JsonProperty("category")
        private String category;

        @JsonProperty("parent_account")
        private String parentAccount;

        @JsonProperty("parent_category")
        private String parentCategory;

        @JsonProperty("closed_status")
        private String closedStatus;

        @JsonProperty("date_close_status")
        private String dateCloseStatus;

        @JsonProperty("insert_date")
        private String insertDate;

        @JsonProperty("update_date")
        private String updateDate;

        @JsonProperty("status")
        private String status;

        @JsonProperty("relationship")
        private String relationship;
    }
}
