package uk.gov.hmcts.opal.documents;

import java.util.List;
import lombok.Getter;
import lombok.Setter;
import uk.gov.hmcts.opal.documents.model.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentEntity;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;

@Getter
@Setter
public class DocumentContext {

    private DocumentEntity documentEntity;
    private DocumentInstanceEntity documentInstanceEntity;
    private BusinessUnitEntity businessUnitEntity;
    private DocumentHeaderEntity documentHeaderEntity;
    private List<ImpositionEntity> impositionEntities;
    private DefendantAccountEntity defendantAccountEntity;
    private PartyEntity debtorPartyEntity;
    private PartyEntity defendantPartyEntity;
    private DebtorDetailEntity debtorDetailEntity;

    protected DocumentContext(DocumentInstanceEntity documentInstanceEntity) {
        this.documentInstanceEntity = documentInstanceEntity;
        this.documentEntity = documentInstanceEntity.getDocument();
        this.businessUnitEntity = documentInstanceEntity.getBusinessUnit();
    }


    public boolean doesNotHasDocumentElement(DocumentElement documentElement) {
        return !hasOneOfDocumentElement(documentElement);
    }

    public boolean hasOneOfDocumentElement(DocumentElement... documentElement) {
        for (DocumentElement element : documentElement) {
            if (documentEntity.getDocumentElements().contains(element)) {
                return true;
            }
        }
        return false;
    }
}
