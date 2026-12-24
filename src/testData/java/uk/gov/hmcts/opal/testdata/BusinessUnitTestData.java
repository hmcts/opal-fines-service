package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;

/**
 * Builds BusinessUnitEntity test data for unit and integration tests.
 */
public final class BusinessUnitTestData {

    private BusinessUnitTestData() {
    }

    public static BusinessUnitEntity.BusinessUnitEntityBuilder<?, ?> builder() {
        return BusinessUnitEntity.builder()
            .businessUnitId(TestData.DATABASE_INSERTS_ENABLED ? AssignedTestDataKeys.businessUnitId() : (short) 55)
            .businessUnitName("Creditor unit")
            .businessUnitCode("CU");
    }
}
