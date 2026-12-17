package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.documents.model.LocalisedText;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderAddress;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;

class DocumentHeaderMapperTest {

    private final DocumentHeaderMapper mapper = Mappers.getMapper(DocumentHeaderMapper.class);

    @Test
    void toHeader_mapsBothLanguagesAndContactDetails() {
        DocumentHeaderEntity source = DocumentHeaderEntity.builder()
            .nameEn("English unit")
            .nameCy("Welsh unit")
            .addressEn(new DocumentHeaderAddress("EN 1", "EN 2", "EN 3", "EN 4", "EN 5"))
            .addressCy(new DocumentHeaderAddress("CY 1", "CY 2", "CY 3", "CY 4", "CY 5"))
            .postcode("TE1 1ST")
            .telephone1("01632 960001")
            .telephone2("01632 960002")
            .emailAddress("unit@example.invalid")
            .build();

        assertThat(mapper.toHeader(source)).isEqualTo(Header.builder()
            .unitName(new LocalisedText("English unit", "Welsh unit"))
            .unitAddressLine1(new LocalisedText("EN 1", "CY 1"))
            .unitAddressLine2(new LocalisedText("EN 2", "CY 2"))
            .unitAddressLine3(new LocalisedText("EN 3", "CY 3"))
            .unitAddressLine4(new LocalisedText("EN 4", "CY 4"))
            .unitAddressLine5(new LocalisedText("EN 5", "CY 5"))
            .unitPostcode("TE1 1ST")
            .unitTelephoneNumber1("01632 960001")
            .unitTelephoneNumber2("01632 960002")
            .unitEmail("unit@example.invalid")
            .build());
    }

    @Test
    void toHeader_handlesMissingWelshAddressAndOptionalEnglishLines() {
        Header mapped = mapper.toHeader(DocumentHeaderEntity.builder()
            .nameEn("English unit")
            .addressEn(new DocumentHeaderAddress("EN 1", null, null, null, null))
            .build());

        assertThat(mapped.getUnitName()).isEqualTo(new LocalisedText("English unit", null));
        assertThat(mapped.getUnitAddressLine1()).isEqualTo(new LocalisedText("EN 1", null));
        assertThat(mapped.getUnitAddressLine2()).isEqualTo(new LocalisedText(null, null));
        assertThat(mapped.getUnitAddressLine3()).isEqualTo(new LocalisedText(null, null));
        assertThat(mapped.getUnitAddressLine4()).isEqualTo(new LocalisedText(null, null));
        assertThat(mapped.getUnitAddressLine5()).isEqualTo(new LocalisedText(null, null));
    }

    @Test
    void toHeader_handlesMissingEnglishAddress() {
        Header mapped = mapper.toHeader(DocumentHeaderEntity.builder()
            .addressCy(new DocumentHeaderAddress("CY 1", null, null, null, null))
            .build());

        assertThat(mapped.getUnitAddressLine1()).isEqualTo(new LocalisedText(null, "CY 1"));
    }

    @Test
    void toHeader_returnsNullForNullSource() {
        assertThat(mapper.toHeader(null)).isNull();
    }
}
