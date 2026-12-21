package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;

/**
 * Builds DebtorDetailEntity test data for unit and integration tests.
 */
public final class DebtorDetailTestData {

    private DebtorDetailTestData() {
    }

    public static DebtorDetailEntity.DebtorDetailEntityBuilder builder() {
        return DebtorDetailEntity.builder()
            .partyId(456L)
            .employerName("Test Employer")
            .employerAddressLine1("Employer 1")
            .employerAddressLine2("Employer 2")
            .employerAddressLine3("Employer 3")
            .employerAddressLine4("Employer 4")
            .employerAddressLine5("Employer 5")
            .employerPostcode("TE2 2ST")
            .employeeReference("TEST-EMP")
            .vehicleMake("Test make")
            .vehicleRegistration("TEST-REG");
    }
}
