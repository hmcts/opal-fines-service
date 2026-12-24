package uk.gov.hmcts.opal.repository;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.opal.entity.offence.OffenceOpalEntity;

import java.util.function.Function;

@Repository
public interface OffenceOpalRepository extends JpaRepository<OffenceOpalEntity, String>,
    JpaSpecificationExecutor<OffenceOpalEntity> {

    @Override
    @EntityGraph(value = OffenceOpalEntity.ENTITY_GRAPH_LITE, type = EntityGraph.EntityGraphType.FETCH)
    <S extends OffenceOpalEntity, R> R findBy(
        Specification<OffenceOpalEntity> spec,
        Function<? super JpaSpecificationExecutor.SpecificationFluentQuery<S>, R> queryFunction
    );
}
