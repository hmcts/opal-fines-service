package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.opal.documents.model.LocalisedText;

class DocumentElementMapperSupportTest {

    private final DocumentElementMapperSupport support = new DocumentElementMapperSupport() {
    };

    @Test
    void toBigDecimalOrZero_defaultsNullToZero() {
        assertThat(support.toBigDecimalOrZero(null)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @ParameterizedTest
    @CsvSource({"-123.45", "0.00", "67.89"})
    void toBigDecimalOrZero_preservesValue(BigDecimal value) {
        assertThat(support.toBigDecimalOrZero(value)).isSameAs(value);
    }

    @ParameterizedTest
    @CsvSource({"English, Welsh, Welsh", "English, , English", "English, '', ''", ", Welsh, Welsh", ", ,"})
    void toLocalisedText_defaultsOnlyNullWelshToEnglish(String en, String cy, String expectedCy) {
        assertThat(support.toLocalisedText(en, cy)).isEqualTo(new LocalisedText(en, expectedCy));
    }

    @Test
    void toLocalisedText_withEnglishOnly_usesItForBothLanguages() {
        assertThat(support.toLocalisedText("English")).isEqualTo(new LocalisedText("English", "English"));
    }
}
