package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;

/**
 * Builds ResultLegacyEntity test data for unit and integration tests.
 */
public final class ResultLegacyTestData {

    private ResultLegacyTestData() {
    }

    public static ResultLegacyEntity.ResultLegacyEntityBuilder<?, ?> builder() {
        return ResultLegacyEntity.builder()
            .resultId(TestData.DATABASE_INSERTS_ENABLED ? AssignedTestDataKeys.resultId() : "TEST")
            .resultTitle("English result")
            .resultTitleCy("Welsh result");
    }
}
