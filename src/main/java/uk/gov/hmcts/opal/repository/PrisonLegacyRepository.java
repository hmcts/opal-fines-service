package uk.gov.hmcts.opal.repository;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.Repository;
import uk.gov.hmcts.opal.entity.PrisonLegacyEntity;

public interface PrisonLegacyRepository extends Repository<PrisonLegacyEntity, Long> {

    List<Summary> findAllBy(Sort sort);

    List<Summary> findAllByBusinessUnit_BusinessUnitId(Short businessUnitId, Sort sort);

    interface Summary {

        Long getPrisonId();

        String getName();
    }
}
