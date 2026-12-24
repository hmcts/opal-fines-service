package uk.gov.hmcts.opal.documents;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.common.exceptions.bespoke.BusinessRuleViolationException;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.DocumentSubject;

@Service
public class DocumentElementsMappingService {

    private final List<AbstractDocumentElementsMappingService<?>> documentElementsMappingServices;

    public DocumentElementsMappingService(
        CreditorDocumentElementsMappingService creditorDocumentElementsMappingService) {
        documentElementsMappingServices = List.of(
            creditorDocumentElementsMappingService
        );
    }


    @Transactional(readOnly = true)
    public GeneratedDocumentData generateDocumentData(DocumentInstanceEntity documentInstanceEntity) {
        DocumentSubject documentSubject = documentInstanceEntity.getDocument().getDocumentSubject();

        AbstractDocumentElementsMappingService<?> documentElementsMappingService =
            documentElementsMappingServices.stream()
                .filter(service -> service.supports(documentInstanceEntity))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolationException("Unsupported document",
                    "No mapping service found for document subject: " + documentSubject));

        return documentElementsMappingService.generateDocumentData(documentInstanceEntity);
    }
}
