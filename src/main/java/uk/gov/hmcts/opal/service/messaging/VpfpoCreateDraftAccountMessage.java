package uk.gov.hmcts.opal.service.messaging;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSnapshots.Snapshot;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record VpfpoCreateDraftAccountMessage(
    @JsonProperty("draft_account_id") Long draftAccountId,
    @JsonProperty("created_at") OffsetDateTime createdDate,
    @JsonProperty("validated_at") OffsetDateTime validatedDate,

    // PO-10317: incoming value is PSA/LJA; Fines resolves the actual BU ID.
    @JsonProperty(value = "business_unit_id", required = true) Short ljaCode,

    @JsonProperty(value = "account", required = true) ObjectNode account,
    @JsonProperty("account_snapshot") Snapshot accountSnapshot,
    @JsonProperty(value = "account_type", required = true) DraftAccountType accountType,
    @JsonProperty("account_status") DraftAccountStatus accountStatus,
    @JsonProperty("status_message") String statusMessage,
    @JsonProperty("timeline_data") Object timelineData,
    @JsonProperty("source") DraftAccountSource source,
    @JsonProperty("source_reference") Long sourceReference
) {
}
