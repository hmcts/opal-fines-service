package uk.gov.hmcts.opal.service.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;
import uk.gov.hmcts.opal.repository.DocumentHeaderRepository;

@Service
@RequiredArgsConstructor
public class DocumentHeaderRepositoryService {

    protected final DocumentHeaderRepository documentHeaderRepository;

    public DocumentHeaderEntity getDocumentHeaderByBusinessUnitId(short businessUnitId) {
        return documentHeaderRepository.findById(businessUnitId)
            .orElseThrow(() -> new IllegalArgumentException(
                "Document header not found: business unit id" + businessUnitId));
    }
}
