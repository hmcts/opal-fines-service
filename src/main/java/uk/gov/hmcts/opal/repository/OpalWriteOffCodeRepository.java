package uk.gov.hmcts.opal.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.Repository;
import uk.gov.hmcts.opal.entity.OpalWriteOffCategory;
import uk.gov.hmcts.opal.entity.OpalWriteOffCodeEntity;

public interface OpalWriteOffCodeRepository extends Repository<OpalWriteOffCodeEntity, String> {

    List<OpalWriteOffCodeEntity> findAllByOrderByWriteOffCodeIdAsc();

    List<OpalWriteOffCodeEntity> findByCategoryInOrderByWriteOffCodeIdAsc(Collection<OpalWriteOffCategory> categories);
}
