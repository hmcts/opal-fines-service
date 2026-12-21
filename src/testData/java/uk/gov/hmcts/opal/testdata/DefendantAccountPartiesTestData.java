package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountPartiesEntity;

/**
 * Builds DefendantAccountPartiesEntity test data with a scenario-supplied account and party.
 */
public final class DefendantAccountPartiesTestData {

    private DefendantAccountPartiesTestData() {
    }

    public static DefendantAccountPartiesEntity.DefendantAccountPartiesEntityBuilder builder() {
        return DefendantAccountPartiesEntity.builder()
            .defendantAccountPartyId(TestData.DATABASE_INSERTS_ENABLED ? null : 1L)
            .associationType(AssociationType.DEFENDANT).debtor(true);
    }
}
