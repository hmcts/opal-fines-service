package uk.gov.hmcts.opal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor

public class PaymentCardRequest {

    @JsonProperty("domain")
    private String domain;

    @JsonProperty("fines_interface_job_id")
    private Long finesInterfaceJobId;

    @JsonProperty("payment_card_requests")
    private List<CardRequest> paymentCardRequests;

    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    @Builder
    public static class CardRequest {

        @JsonProperty("business_unit_id")
        private Integer businessUnitId;

        @JsonProperty("allpay_client_code")
        private String allPayClientCode;

        @JsonProperty("account_number")
        private String accountNumber;

        @JsonProperty("debtor_party_id")
        private Integer debtorPartyId;

        @JsonProperty("debtor_association_type")
        private String debtorAssociationType;

        @JsonProperty("debtor_title_initials")
        private String debtorTitleInitials;

        @JsonProperty("debtor_name")
        private String debtorNameOnCard;

        @JsonProperty("name_on_card")
        private String nameOnCard;

        @JsonProperty("address_line_1")
        private String addressLine1;

        @JsonProperty("address_line_2")
        private String addressLine2;

        @JsonProperty("address_line_3")
        private String addressLine3;

        @JsonProperty("address_line_4")
        private String addressLine4;

        @JsonProperty("postcode")
        private String postCode;
    }
}
