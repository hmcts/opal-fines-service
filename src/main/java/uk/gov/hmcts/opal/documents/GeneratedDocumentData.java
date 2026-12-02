package uk.gov.hmcts.opal.documents;

import lombok.AllArgsConstructor;
import lombok.Data;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;

@Data
@AllArgsConstructor
public class GeneratedDocumentData {

    private DocumentData documentData;
    private PDPLInformation pdplInformation;

}
