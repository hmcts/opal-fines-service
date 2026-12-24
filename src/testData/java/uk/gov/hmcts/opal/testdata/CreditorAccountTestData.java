package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;

/**
 * Builds CreditorAccountEntity test data for unit and integration tests.
 */
public final class CreditorAccountTestData {

    private CreditorAccountTestData() {
    }

    public static CreditorAccountEntity.CreditorAccountEntityBuilder<?, ?> builder() {
        return CreditorAccountEntity.builder()
            .creditorAccountId(TestData.DATABASE_INSERTS_ENABLED ? null : 123L)
            .creditorAccountType(CreditorAccountType.MN)
            .bankSortCode("000000")
            .bankAccountNumber("00000000")
            .bankAccountReference("TEST-REF");
    }
}
