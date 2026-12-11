package uk.gov.hmcts.opal.service.opal;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DocumentEntity;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;
import uk.gov.hmcts.opal.entity.DocumentInstanceSource;
import uk.gov.hmcts.opal.entity.document.DocumentEntityStatus;
import uk.gov.hmcts.opal.repository.DocumentInstanceRepository;
import uk.gov.hmcts.opal.repository.DocumentRepository;
import uk.gov.hmcts.opal.util.DocumentIdConstants;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.DocumentService")
public class DocumentService {

    private final DocumentInstanceRepository documentInstanceRepository;

    private final DocumentRepository documentRepository;

    private final BusinessUnitService businessUnitService;

    private final Clock clock;

    public void createDocumentInstance(Long defAccountId, short businessUnitId) {

        // Look up the document template
        DocumentEntity doc = documentRepository.findByDocumentId(DocumentIdConstants.TTPLET).orElseThrow();

        DocumentInstanceEntity documentInstanceEntity = DocumentInstanceEntity.builder()
            .document(doc)
            .businessUnit(businessUnitService.getBusinessUnit(businessUnitId))
            .requestedAt(LocalDateTime.now(clock))
            .requestedBy("generatedby") //will be fixed in PO-11379
            .requestedByName("generatedby") //will be fixed in PO-11379
            .templateName("placeholder") //will be fixed in PO-11379
            .source(DocumentInstanceSource.AUTO)///will be fixed in PO-11379
            .associatedRecordId(defAccountId)
            .associatedRecordType(AssociatedRecordType.DEFENDANT_ACCOUNTS)
            .status(DocumentEntityStatus.NEW)
            .build();

        documentInstanceRepository.save(documentInstanceEntity);

        log.debug(":createDocumentInstance: Created document instance for defAccountId={} BU={}",
            defAccountId, businessUnitId);
    }
}
