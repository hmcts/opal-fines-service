package uk.gov.hmcts.opal.documents;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentEntity;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.DocumentInstanceTestData;
import uk.gov.hmcts.opal.testdata.DocumentTestData;

class DocumentContextTest {

    @Test
    void constructor_initialisesContextFromDocumentInstance() {
        DocumentEntity document = DocumentTestData.builder()
            .documentElements(List.of(DocumentElement.DOCUMENT))
            .build();
        BusinessUnitEntity businessUnit = BusinessUnitTestData.builder()
            .build();
        DocumentInstanceEntity instance = DocumentInstanceTestData.builder()
            .document(document)
            .businessUnit(businessUnit)
            .build();

        DocumentContext context = new DocumentContext(instance);

        assertThat(context.getDocumentInstanceEntity()).isSameAs(instance);
        assertThat(context.getDocumentEntity()).isSameAs(document);
        assertThat(context.getBusinessUnitEntity()).isSameAs(businessUnit);
    }

    @Test
    void constructor_allowsDocumentInstanceWithoutBusinessUnit() {
        DocumentContext context = contextWithElements(DocumentElement.DOCUMENT);

        assertThat(context.getBusinessUnitEntity()).isNull();
        assertThat(context.hasOneOfDocumentElement(DocumentElement.DOCUMENT)).isTrue();
    }

    @Nested
    class HasOneOfDocumentElement {

        @ParameterizedTest
        @CsvSource({"DOCUMENT, HEADER", "HEADER, DOCUMENT"})
        void returnsTrueWhenAnyRequestedElementIsSelected(DocumentElement first, DocumentElement second) {
            DocumentContext context = contextWithElements(DocumentElement.DOCUMENT);

            assertThat(context.hasOneOfDocumentElement(first, second)).isTrue();
        }

        @Test
        void returnsFalseWhenNoneOfTheRequestedElementsAreSelected() {
            DocumentContext context = contextWithElements(DocumentElement.DOCUMENT, DocumentElement.HEADER);

            assertThat(context.hasOneOfDocumentElement(DocumentElement.ACCOUNT, DocumentElement.DEBTOR)).isFalse();
        }

        @Test
        void returnsFalseWhenNoElementsAreRequested() {
            DocumentContext context = contextWithElements(DocumentElement.DOCUMENT);

            assertThat(context.hasOneOfDocumentElement()).isFalse();
        }

        @Test
        void returnsFalseWhenDocumentHasNoElements() {
            DocumentContext context = contextWithElements();

            assertThat(context.hasOneOfDocumentElement(DocumentElement.DOCUMENT)).isFalse();
        }
    }

    @Nested
    class DoesNotHasDocumentElement {

        @ParameterizedTest
        @CsvSource({"DOCUMENT, false", "HEADER, true"})
        void reportsWhetherElementIsAbsent(DocumentElement element, boolean expected) {
            DocumentContext context = contextWithElements(DocumentElement.DOCUMENT);

            assertThat(context.doesNotHasDocumentElement(element)).isEqualTo(expected);
        }

        @Test
        void returnsTrueWhenDocumentHasNoElements() {
            DocumentContext context = contextWithElements();

            assertThat(context.doesNotHasDocumentElement(DocumentElement.DOCUMENT)).isTrue();
        }
    }

    private DocumentContext contextWithElements(DocumentElement... elements) {
        return new DocumentContext(DocumentInstanceTestData.builder()
            .document(DocumentTestData.builder()
                .documentElements(List.of(elements))
                .build())
            .build());
    }
}
