package uk.gov.hmcts.opal.dto.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.opal.dto.ToJsonString;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Enforcer implements ToJsonString {

    @JsonProperty("enforcer_id")
    private Long enforcerId;

    @JsonProperty("enforcer_code")
    private Short enforcerCode;

    @JsonProperty("enforcer_name")
    private String enforcerName;
}
