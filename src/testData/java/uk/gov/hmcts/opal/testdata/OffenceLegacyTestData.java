package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.offence.OffenceLegacyEntity;

/**
 * Builds OffenceLegacyEntity test data for unit and integration tests.
 */
public final class OffenceLegacyTestData {

    private OffenceLegacyTestData() {
    }

    public static OffenceLegacyEntity.OffenceLegacyEntityBuilder<?, ?> builder() {
        return OffenceLegacyEntity.builder()
            .offenceId(TestData.DATABASE_INSERTS_ENABLED ? null : 789L)
            .cjsCode("LINKED")
            .offenceTitle("English offence");
    }
}
