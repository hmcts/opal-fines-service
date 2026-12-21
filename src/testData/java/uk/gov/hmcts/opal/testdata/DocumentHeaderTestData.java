package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;

/**
 * Fresh canonical DocumentHeader fixtures shared by unit and integration tests.
 */
public final class DocumentHeaderTestData {

    private DocumentHeaderTestData() {
    }

    public static DocumentHeaderEntity.DocumentHeaderEntityBuilder builder() {
        return DocumentHeaderEntity.builder()
            .nameEn("English unit")
            .nameCy("Welsh unit")
            .postcode("TE1 1ST")
            .telephone1("01632 960001")
            .telephone2("01632 960002")
            .emailAddress("unit@example.invalid");
    }
}
