package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Header {

    @JsonProperty("unit_name")
    private LocalisedText unitName;

    @JsonProperty("unit_address_line_1")
    private LocalisedText unitAddressLine1;

    @JsonProperty("unit_address_line_2")
    private LocalisedText unitAddressLine2;

    @JsonProperty("unit_address_line_3")
    private LocalisedText unitAddressLine3;

    @JsonProperty("unit_address_line_4")
    private LocalisedText unitAddressLine4;

    @JsonProperty("unit_address_line_5")
    private LocalisedText unitAddressLine5;

    @JsonProperty("unit_postcode")
    private String unitPostcode;

    @JsonProperty("unit_telephone_number_1")
    private String unitTelephoneNumber1;


    @JsonProperty("unit_telephone_number_2")
    private String unitTelephoneNumber2;

    @JsonProperty("unit_email")
    private String unitEmail;
}
