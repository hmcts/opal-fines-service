package uk.gov.hmcts.opal.testdata;

import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;

/**
 * Fresh canonical DocumentInstance fixtures shared by unit and integration tests.
 */
public final class DocumentInstanceTestData {

    private DocumentInstanceTestData() {
    }

    public static DocumentInstanceEntity.DocumentInstanceEntityBuilder builder() {
        return DocumentInstanceEntity.builder()
            .documentInstanceId(TestData.DATABASE_INSERTS_ENABLED ? null : 456L)
            .associatedRecordType(AssociatedRecordType.IMPOSITIONS)
            .associatedRecordId(123L);
    }
}
