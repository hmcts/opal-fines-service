package uk.gov.hmcts.opal.service.persistence;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;

@Service
@RequiredArgsConstructor
public class OpalEnforcerRepositoryService {

    private final OpalEnforcerRepository opalEnforcerRepository;

    @Transactional(readOnly = true)
    public Optional<OpalEnforcerEntity> findByCode(Short code) {
        return Optional.ofNullable(code).flatMap(opalEnforcerRepository::findById);
    }
}
