package uk.gov.hmcts.opal.documents;

import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.documents.model.DocumentElement;
import uk.gov.hmcts.opal.documents.model.DocumentSubject;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.mapper.document.DocumentAccountMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDebtorMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentHeaderMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentImpositionMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentInstanceMapper;
import uk.gov.hmcts.opal.service.ImpositionService;
import uk.gov.hmcts.opal.service.persistence.DebtorDetailRepositoryService;
import uk.gov.hmcts.opal.service.persistence.DocumentHeaderRepositoryService;

@Service
public class CreditorDocumentElementsMappingService
    extends AbstractDocumentElementsMappingService<DocumentContext> {

    private final Set<AssociatedRecordType> supportedAssociatedRecordTypes = Set.of(AssociatedRecordType.IMPOSITIONS);

    private final DocumentAccountMapper documentAccountMapper;
    private final ImpositionService impositionService;

    public CreditorDocumentElementsMappingService(DocumentHeaderRepositoryService documentHeaderRepositoryService,
        DebtorDetailRepositoryService debtorDetailRepositoryService, DocumentHeaderMapper documentHeaderMapper,
        DocumentInstanceMapper documentInstanceMapper, DocumentImpositionMapper documentImpositionMapper,
        DocumentDebtorMapper documentDebtorMapper, DocumentAccountMapper documentAccountMapper,
        ImpositionService impositionService) {
        super(documentHeaderRepositoryService, debtorDetailRepositoryService, documentHeaderMapper,
            documentInstanceMapper, documentImpositionMapper, documentDebtorMapper);
        this.documentAccountMapper = documentAccountMapper;
        this.impositionService = impositionService;
    }


    @Override
    protected Account getAccount(DocumentContext context) {
        if (context.doesNotHasDocumentElement(DocumentElement.ACCOUNT)) {
            return null;
        }
        ImpositionEntity impositionEntity = getOrFetchAssociatedImposition(context);
        return documentAccountMapper.toAccount(impositionEntity);
    }

    @Override
    protected DocumentContext buildContext(DocumentInstanceEntity documentInstanceEntity) {
        return new DocumentContext(documentInstanceEntity);
    }

    @Override
    public boolean supports(DocumentInstanceEntity documentInstanceEntity) {
        DocumentSubject documentSubject = documentInstanceEntity.getDocument().getSubject();
        return documentSubject == DocumentSubject.CREDITOR
            && supportedAssociatedRecordTypes.contains(documentInstanceEntity.getAssociatedRecordType());
    }


    //Context support methods
    @Override
    protected List<ImpositionEntity> getOrFetchAssociatedImpositions(DocumentContext context) {
        if (context.getImpositionEntities() != null) {
            return context.getImpositionEntities();
        }
        if (context.getDocumentInstanceEntity().getAssociatedRecordType() == AssociatedRecordType.IMPOSITIONS) {
            context.setImpositionEntities(List.of(
                impositionService.getImpositionById(context.getDocumentInstanceEntity().getAssociatedRecordId())
            ));
            return context.getImpositionEntities();
        } else {
            throw new IllegalArgumentException(
                "Unsupported associated record type: " + context.getDocumentInstanceEntity().getAssociatedRecordType());
        }
    }

    private ImpositionEntity getOrFetchAssociatedImposition(DocumentContext context) {
        List<ImpositionEntity> impositionEntities = getOrFetchAssociatedImpositions(context);
        if (impositionEntities == null || impositionEntities.isEmpty()) {
            throw new IllegalArgumentException(
                "No impositions found for document instance: " + context.getDocumentInstanceEntity()
                    .getDocumentInstanceId());
        } else {
            return impositionEntities.getFirst();
        }
    }

    @Override
    protected DefendantAccountEntity getOrFetchAssociatedDefendantAccountEntity(DocumentContext context) {
        if (context.getDefendantAccountEntity() != null) {
            return context.getDefendantAccountEntity();
        }
        ImpositionEntity impositionEntity = getOrFetchAssociatedImposition(context);
        context.setDefendantAccountEntity(impositionEntity.getDefendantAccount());
        return context.getDefendantAccountEntity();
    }
}
