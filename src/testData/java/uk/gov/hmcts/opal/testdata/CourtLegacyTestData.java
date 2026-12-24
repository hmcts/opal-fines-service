package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;

/**
 * Builds CourtLegacyEntity test data with a scenario-supplied business unit.
 */
public final class CourtLegacyTestData {

    private CourtLegacyTestData() {
    }

    public static CourtLegacyEntity.CourtLegacyEntityBuilder<?, ?> builder() {
        return CourtLegacyEntity.builder()
            .courtId(TestData.DATABASE_INSERTS_ENABLED ? null : 551001L)
            .courtCode((short) 101)
            .name("Graph Test Court")
            .addressLine1("1 Justice Street")
            .postcode("GT1 1GT")
            .courtType("MC")
            .division("01");
    }
}
