package uk.gov.hmcts.opal.testdata;

import java.util.List;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentEntity;
import uk.gov.hmcts.opal.entity.DocumentSubject;

/**
 * Builds DocumentEntity test data for unit and integration tests.
 */
public final class DocumentTestData {

    private DocumentTestData() {
    }

    public static DocumentEntity.DocumentEntityBuilder builder() {
        return DocumentEntity.builder()
            .documentSubject(DocumentSubject.CREDITOR)
            .documentElements(List.of(DocumentElement.IMPOSITIONS));
    }
}
