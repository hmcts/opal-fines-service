package uk.gov.hmcts.opal.documents;

import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.common.exceptions.bespoke.BusinessRuleViolationException;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.Defendant;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.DocumentElement;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.mapper.document.DocumentAccountMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDebtorMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentDefendantMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentHeaderMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentImpositionMapper;
import uk.gov.hmcts.opal.mapper.document.DocumentInstanceMapper;
import uk.gov.hmcts.opal.service.persistence.DebtorDetailRepositoryService;
import uk.gov.hmcts.opal.service.persistence.DocumentHeaderRepositoryService;

@RequiredArgsConstructor
public abstract class AbstractDocumentElementsMappingService<C extends DocumentContext> {

    //Services
    protected final DocumentHeaderRepositoryService documentHeaderRepositoryService;
    private final DebtorDetailRepositoryService debtorDetailRepositoryService;

    //Mappers
    protected final DocumentHeaderMapper documentHeaderMapper;
    protected final DocumentInstanceMapper documentInstanceMapper;
    protected final DocumentImpositionMapper documentImpositionMapper;
    protected final DocumentDebtorMapper documentDebtorMapper;
    protected final DocumentAccountMapper documentAccountMapper;
    protected final DocumentDefendantMapper documentDefendantMapper;


    @Transactional(readOnly = true)
    public GeneratedDocumentData generateDocumentData(DocumentInstanceEntity documentInstanceEntity) {
        if (!supports(documentInstanceEntity)) {
            throw new BusinessRuleViolationException("Unsupported Document subject", "Only CREDITOR is implemented");
        }

        C context = buildContext(documentInstanceEntity);
        PDPLInformation pdplInformation = new PDPLInformation();
        DocumentData documentData = new DocumentData();

        documentData.setHeader(getDocumentHeader(context));
        documentData.setAccount(getAccount(context));
        documentData.setDebtor(getDebtor(context, pdplInformation));
        documentData.setDefendant(getDefendant(context, pdplInformation));
        documentData.setImpositions(getImpositions(context, pdplInformation));
        documentData.setDocument(getDocument(context));

        return new GeneratedDocumentData(documentData, pdplInformation);
    }

    protected Defendant getDefendant(C context, PDPLInformation pdplInformation) {
        if (context.doesNotHasDocumentElement(DocumentElement.DEFENDANT)) {
            return null;
        }
        DefendantAccountEntity account = getOrFetchAssociatedDefendantAccountEntity(context);
        PartyEntity defendantParty = getOrFetchAssociatedDefendantParty(context);
        pdplInformation.addDefendantAccountId(account.getDefendantAccountId());
        return documentDefendantMapper.toDefendant(defendantParty);
    }

    protected Debtor getDebtor(C context, PDPLInformation pdplInformation) {
        if (context.doesNotHasDocumentElement(DocumentElement.DEBTOR)) {
            return null;
        }
        DefendantAccountEntity defendantAccountEntity = getOrFetchAssociatedDefendantAccountEntity(context);
        PartyEntity debtorPartyEntity = getOrFetchAssociatedDebtorParty(context);
        PartyEntity defendantPartyEntity = getOrFetchAssociatedDefendantParty(context);
        DebtorDetailEntity debtorDetailEntity = getOrFetchAssociatedDebtorDetail(context);

        return documentDebtorMapper.toDebtor(
            defendantAccountEntity,
            debtorPartyEntity,
            debtorDetailEntity,
            defendantPartyEntity,
            pdplInformation
        );
    }

    protected Account getAccount(C context) {
        if (context.doesNotHasDocumentElement(DocumentElement.ACCOUNT)) {
            return null;
        }
        DefendantAccountEntity defendantAccountEntity = getOrFetchAssociatedDefendantAccountEntity(context);
        DebtorDetailEntity debtorDetailEntity = getOrFetchAssociatedDebtorDetail(context);

        return documentAccountMapper.toAccount(defendantAccountEntity, debtorDetailEntity);
    }

    protected abstract C buildContext(DocumentInstanceEntity documentInstanceEntity);

    public abstract boolean supports(DocumentInstanceEntity documentInstanceEntity);


    protected List<DocumentImposition> getImpositions(C context, PDPLInformation pdplInformation) {
        if (context.doesNotHasDocumentElement(DocumentElement.IMPOSITIONS)) {
            return Collections.emptyList();
        }

        List<ImpositionEntity> impositionEntities = getOrFetchAssociatedImpositions(context);
        return impositionEntities.stream()
            .map(impositionEntity -> documentImpositionMapper.toImposition(impositionEntity, pdplInformation))
            .toList();
    }


    protected Document getDocument(C context) {
        if (context.doesNotHasDocumentElement(DocumentElement.DOCUMENT)) {
            return null;
        }
        return documentInstanceMapper.toDocument(context.getDocumentInstanceEntity());
    }

    protected Header getDocumentHeader(C context) {
        if (context.doesNotHasDocumentElement(DocumentElement.HEADER)) {
            return null;
        }
        short businessUnitId = context.getBusinessUnitEntity().getBusinessUnitId();

        DocumentHeaderEntity documentHeaderEntity =
            documentHeaderRepositoryService.getDocumentHeaderByBusinessUnitId(businessUnitId);

        return documentHeaderMapper.toHeader(documentHeaderEntity);
    }

    //Context support methods
    protected abstract List<ImpositionEntity> getOrFetchAssociatedImpositions(C context);

    protected abstract DefendantAccountEntity getOrFetchAssociatedDefendantAccountEntity(C context);

    //Defaulted
    protected DebtorDetailEntity getOrFetchAssociatedDebtorDetail(C context) {
        if (context.getDebtorDetailEntity() != null) {
            return context.getDebtorDetailEntity();
        }
        PartyEntity debtorPartyEntity = getOrFetchAssociatedDebtorParty(context);
        context.setDebtorDetailEntity(
            debtorDetailRepositoryService.findByPartyIdOrThrow(debtorPartyEntity.getPartyId())
        );
        return context.getDebtorDetailEntity();
    }

    protected PartyEntity getOrFetchAssociatedDefendantParty(C context) {
        if (context.getDefendantPartyEntity() != null) {
            return context.getDefendantPartyEntity();
        }
        DefendantAccountEntity defendantAccountEntity = getOrFetchAssociatedDefendantAccountEntity(context);
        context.setDefendantPartyEntity(defendantAccountEntity.getDefendantParty());
        return context.getDefendantPartyEntity();
    }

    protected PartyEntity getOrFetchAssociatedDebtorParty(C context) {
        if (context.getDebtorPartyEntity() != null) {
            return context.getDebtorPartyEntity();
        }
        DefendantAccountEntity defendantAccountEntity = getOrFetchAssociatedDefendantAccountEntity(context);
        context.setDebtorPartyEntity(defendantAccountEntity.getDebtorParty());
        return context.getDebtorPartyEntity();
    }
}
