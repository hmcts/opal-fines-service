package uk.gov.hmcts.opal.repository.jpa;

import org.springframework.data.jpa.domain.Specification;
import uk.gov.hmcts.opal.dto.search.EnforcerSearchDto;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity_;

import java.util.Optional;


public class OpalEnforcerSpecs extends AddressCySpecs<OpalEnforcerEntity> {

    public Specification<OpalEnforcerEntity> findBySearchCriteria(EnforcerSearchDto criteria) {
        EnforcerSpecs.validateNumericCriteria(criteria);
        if (criteria.getEnforcerId() != null) {
            throw new InvalidReferenceValidationException("Use enforcerCode instead of enforcerId in Opal mode");
        }
        return Specification.allOf(specificationList(
            findByAddressCyCriteria(criteria),
            notBlank(criteria.getEnforcerCode()).map(OpalEnforcerSpecs::equalsEnforcerCode),
            notBlank(criteria.getWarrantReferenceSequence()).map(OpalEnforcerSpecs::equalsWarrantReferenceSequence),
            notBlank(criteria.getWarrantRegisterSequence()).map(OpalEnforcerSpecs::equalsWarrantRegisterSequence)
        ));
    }

    public Specification<OpalEnforcerEntity> referenceDataFilter(Optional<String> filter) {
        return Specification.allOf(specificationList(
            filter.filter(s -> !s.isBlank()).map(this::likeAnyEnforcer)
        ));
    }

    public static Specification<OpalEnforcerEntity> equalsEnforcerCode(String enforcerCode) {
        return (root, query, builder) ->
            builder.equal(root.get(OpalEnforcerEntity_.enforcerCode), Short.valueOf(enforcerCode));
    }

    public static Specification<OpalEnforcerEntity> equalsWarrantReferenceSequence(String warrantReferenceSequence) {
        return (root, query, builder) -> builder.equal(root.get(OpalEnforcerEntity_.warrantReferenceSequence),
                                                       warrantReferenceSequence);
    }

    public static Specification<OpalEnforcerEntity> equalsWarrantRegisterSequence(String warrantRegisterSequence) {
        return (root, query, builder) -> builder.equal(root.get(OpalEnforcerEntity_.warrantRegisterSequence),
                                                       Integer.valueOf(warrantRegisterSequence));
    }

    public Specification<OpalEnforcerEntity> likeAnyEnforcer(String filter) {
        return Specification.anyOf(
            likeName(filter),
            likeNameCy(filter)
        );
    }

}
