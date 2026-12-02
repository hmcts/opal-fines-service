package uk.gov.hmcts.opal.entity.documentheader;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DocumentHeaderAddress(
    @JsonProperty("address_line_1") String addressLine1,
    @JsonProperty("address_line_2") String addressLine2,
    @JsonProperty("address_line_3") String addressLine3,
    @JsonProperty("address_line_4") String addressLine4,
    @JsonProperty("address_line_5") String addressLine5) {

}
