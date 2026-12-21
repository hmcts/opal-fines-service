package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;

/**
 * Builds DefendantAccountEntity test data for unit and integration tests.
 */
public final class DefendantAccountTestData {

    private DefendantAccountTestData() {
    }

    public static DefendantAccountEntity.DefendantAccountEntityBuilder builder() {
        return DefendantAccountEntity.builder()
            .defendantAccountId(TestData.DATABASE_INSERTS_ENABLED ? null : 123L)
            .accountNumber("DEF456");
    }
}
