package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentImposition {

    private LocalDateTime date;

    private LocalisedText type;

    private BigDecimal amount;

    private BigDecimal balance;

    @JsonProperty("offence_number")
    private String offenceNumber;

    @JsonProperty("offence_title")
    private LocalisedText offenceTitle;

    private BigDecimal paid;

    private Creditor creditor;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Creditor {

        private String name;

        private Address address;

        private String accountNumber;

        private String accountNumberSuffix;

        @JsonProperty("bank_sort_code")
        private String bankSortCode;

        @JsonProperty("bank_account_number")
        private String bankAccountNumber;

        @JsonProperty("bank_account_reference")
        private String bankAccountReference;
    }
}
