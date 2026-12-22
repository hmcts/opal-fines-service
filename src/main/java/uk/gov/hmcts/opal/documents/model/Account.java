package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Account {

    @JsonProperty("bu_name")
    private String buName;

    @JsonProperty("account_number")
    private String accountNumber;

    @JsonProperty("account_number_suffix")
    private String accountNumberSuffix;

    private BigDecimal balance;

    @JsonProperty("bu_code")
    private String buCode;

    @JsonProperty("bu_id")
    private Short buId;

    @JsonProperty("notes_1")
    private String notes1;

    @JsonProperty("notes_2")
    private String notes2;

    @JsonProperty("notes_3")
    private String notes3;

    @JsonProperty("suspended_committal_date")
    private LocalDate suspendedCommittalDate;

    @JsonProperty("date_of_transfer")
    private LocalDate dateOfTransfer;

    @JsonProperty("imposed_hearing_date")
    private LocalDate imposedHearingDate;

    @JsonProperty("prosecutor_case_reference")
    private String prosecutorCaseReference;

    @JsonProperty("amount_imposed")
    private BigDecimal amountImposed;

    @JsonProperty("amount_paid")
    private BigDecimal amountPaid;

    @JsonProperty("document_language_preference")
    private String documentLanguagePreference;

    @JsonProperty("document_hearing_preference")
    private String documentHearingPreference;
}
