package uk.gov.hmcts.opal.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PartyEntityTest {

    @Nested
    class GetFullName {

        @ParameterizedTest
        @ValueSource(strings = "Test Organisation")
        @NullAndEmptySource
        void whenOrganisation_returnsOrganisationName(String organisationName) {
            PartyEntity party = PartyEntity.builder()
                .organisation(true)
                .organisationName(organisationName)
                .title("Ms")
                .forenames("Test")
                .surname("Debtor")
                .build();

            assertEquals(organisationName, party.getFullName());
        }

        @ParameterizedTest
        @CsvSource({
            "Ms, Test Example, Debtor, Ms Test Example Debtor",
            ", Test Example, Debtor, Test Example Debtor",
            "Ms, , Debtor, Ms Debtor",
            "Ms, Test Example, , Ms Test Example",
            "Ms, , , Ms",
            ", Test Example, , Test Example",
            ", , Debtor, Debtor",
            ", , , ''"
        })
        void whenIndividual_joinsNonNullNameParts(String title, String forenames, String surname, String expected) {
            PartyEntity party = PartyEntity.builder()
                .organisation(false)
                .organisationName("Ignored organisation")
                .title(title)
                .forenames(forenames)
                .surname(surname)
                .build();

            assertEquals(expected, party.getFullName());
        }
    }

    @Test
    void testGettersAndSetters() {
        PartyEntity party = new PartyEntity();

        // Set values using setters
        party.setPartyId(1L);
        party.setOrganisation(true);
        party.setOrganisationName("Big Acme Corporation");
        party.setSurname("Smith");
        party.setForenames("John James");
        party.setTitle("Mr");
        party.setAddressLine1("22 Acacia Avenue");
        party.setAddressLine2("Hammersmith");
        party.setAddressLine3("Birmingham");
        party.setAddressLine4("Cornwall");
        party.setAddressLine5("Scotland");
        party.setPostcode("SN15 9TT");
        party.setAccountType(PartyAccountType.CREDITOR);
        party.setBirthDate(LocalDate.of(2001, Month.AUGUST, 16));
        party.setAge((short)21);
        party.setNiNumber("FF22446688");
        party.setLastChangedDate(LocalDateTime.of(2023, Month.DECEMBER, 5, 15, 45));

        // Test getters
        assertEquals(Long.valueOf(1L), party.getPartyId());
        assertTrue(party.isOrganisation());
        assertEquals("Big Acme Corporation", party.getOrganisationName());
        assertEquals("Smith", party.getSurname());
        assertEquals("John James", party.getForenames());
        assertEquals("Mr", party.getTitle());
        assertEquals("22 Acacia Avenue", party.getAddressLine1());
        assertEquals("Hammersmith", party.getAddressLine2());
        assertEquals("Birmingham", party.getAddressLine3());
        assertEquals("Cornwall", party.getAddressLine4());
        assertEquals("Scotland", party.getAddressLine5());
        assertEquals("SN15 9TT", party.getPostcode());
        assertEquals(PartyAccountType.CREDITOR, party.getAccountType());
        assertEquals(LocalDate.of(2001, Month.AUGUST, 16), party.getBirthDate());
        assertEquals(Short.valueOf((short) 21), party.getAge());
        assertEquals("FF22446688", party.getNiNumber());
        assertEquals(LocalDateTime.of(2023, Month.DECEMBER, 5, 15, 45), party.getLastChangedDate());
    }

    @Test
    void testLombokMethods() {
        PartyEntity party1 = new PartyEntity();
        party1.setPartyId(1L);

        PartyEntity party2 = new PartyEntity();
        party2.setPartyId(1L);

        PartyEntity differentParty = new PartyEntity();
        differentParty.setPartyId(2L);

        // Test equals method
        assertEquals(party1, party2);
        assertNotEquals(party1, differentParty);

        // Test hashCode method
        assertEquals(party1.hashCode(), party2.hashCode());
        assertNotEquals(party1.hashCode(), differentParty.hashCode());

        // Test toString method
        assertNotNull(party1.toString());
    }
}
