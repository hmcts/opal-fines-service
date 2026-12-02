package uk.gov.hmcts.opal.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;

@Repository
public interface DocumentHeaderRepository extends JpaRepository<DocumentHeaderEntity, Short> {

}
