package uk.gov.hmcts.opal.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.opal.testdata.AliasTestData;

class AliasEntityTest {

    @Nested
    class GetFullName {

        @ParameterizedTest
        @ValueSource(strings = {"Test Organisation", "  Test Organisation  "})
        @EmptySource
        void whenOrganisationNameIsPresent_returnsItUnchanged(String organisationName) {
            AliasEntity alias = AliasTestData.builder()
                .organisationName(organisationName)
                .forenames("Ignored")
                .surname("Individual")
                .build();

            assertEquals(organisationName, alias.getFullName());
        }

        @ParameterizedTest
        @CsvSource({
            "Test Example, Alias, Test Example Alias",
            "'  Test', 'Alias  ', Test Alias",
            "'', Alias, Alias",
            ", Alias, Alias",
            "Test, '', Test",
            "Test, , Test",
            "'', '', ''",
            ", , ''"
        })
        void whenOrganisationNameIsNull_joinsNamesAndTrimsOuterWhitespace(
            String forenames, String surname, String expected) {
            AliasEntity alias = AliasTestData.builder()
                .forenames(forenames)
                .surname(surname)
                .build();

            assertEquals(expected, alias.getFullName());
        }
    }
}
