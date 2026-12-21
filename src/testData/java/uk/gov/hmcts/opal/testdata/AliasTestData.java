package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.AliasEntity;

/**
 * Builds AliasEntity test data for unit and integration tests.
 */
public final class AliasTestData {

    private AliasTestData() {
    }

    public static AliasEntity.AliasEntityBuilder builder() {
        return AliasEntity.builder()
            .sequenceNumber(1)
            .forenames("Alias")
            .surname("One")
            .aliasId(TestData.DATABASE_INSERTS_ENABLED ? null : 1L);
    }
}
