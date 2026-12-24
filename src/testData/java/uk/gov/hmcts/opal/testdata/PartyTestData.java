package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.PartyEntity;

/**
 * Builds PartyEntity test data for unit and integration tests.
 */
public final class PartyTestData {

    private PartyTestData() {
    }

    public static PartyEntity.PartyEntityBuilder builder() {
        return baseBuilder()
            .title("Ms")
            .forenames("Test")
            .surname("Creditor");
    }

    public static PartyEntity.PartyEntityBuilder organisationBuilder() {
        return baseBuilder()
            .organisation(true)
            .organisationName("Test creditor");
    }

    private static PartyEntity.PartyEntityBuilder baseBuilder() {
        return PartyEntity.builder()
            .partyId(TestData.DATABASE_INSERTS_ENABLED ? null : 456L)
            .addressLine1("Line 1")
            .addressLine2("Line 2")
            .addressLine3("Line 3")
            .addressLine4("Line 4")
            .addressLine5("Line 5")
            .postcode("TE1 1ST");
    }
}
