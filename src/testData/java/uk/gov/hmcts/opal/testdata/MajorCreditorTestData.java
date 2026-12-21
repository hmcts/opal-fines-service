package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorEntity;

/**
 * Builds MajorCreditorEntity test data for unit and integration tests.
 */
public final class MajorCreditorTestData {

    private MajorCreditorTestData() {
    }

    public static MajorCreditorEntity.MajorCreditorEntityBuilder<?, ?> builder() {
        return MajorCreditorEntity.builder()
            .name("Test Major Creditor")
            .addressLine1("Line 1")
            .addressLine2("Line 2")
            .addressLine3("Line 3")
            .addressLine4("Line 4")
            .addressLine5("Line 5")
            .postcode("TE1 1ST")
            .majorCreditorId(TestData.DATABASE_INSERTS_ENABLED ? null : 123L);
    }
}
