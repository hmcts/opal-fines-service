package uk.gov.hmcts.opal.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;

public interface OpalEnforcerRepository extends JpaRepository<OpalEnforcerEntity, Short>,
    JpaSpecificationExecutor<OpalEnforcerEntity> {
}
