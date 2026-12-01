package uk.gov.hmcts.opal.dto;

import com.fasterxml.jackson.annotation.JsonFilter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UpdateDraftAccountRequestDto implements ToJsonString {

    @JsonProperty("business_unit_id")
    private Short businessUnitId;

    @JsonProperty("account_status")
    private DraftAccountStatus accountStatus;

    @JsonProperty("reason_text")
    private String reasonText;

    @JsonProperty("timeline_data")
    private Object timelineData;
}
