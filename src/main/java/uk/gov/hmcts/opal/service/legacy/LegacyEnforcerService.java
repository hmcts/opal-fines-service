package uk.gov.hmcts.opal.service.legacy;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.AddressEntity_;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersReferenceDataResponse;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.generated.model.EnforcersSummary;
import uk.gov.hmcts.opal.mapper.LegacyEnforcerMapper;
import uk.gov.hmcts.opal.repository.EnforcerRepository;
import uk.gov.hmcts.opal.repository.jpa.EnforcerSpecs;
import uk.gov.hmcts.opal.service.iface.EnforcerServiceInterface;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LegacyEnforcerService implements EnforcerServiceInterface {

    private final EnforcerRepository enforcerRepository;
    private final LegacyEnforcerMapper mapper;
    private final EnforcerSpecs specs = new EnforcerSpecs();

    @Override
    public EnforcersObject getEnforcerById(Long enforcerId) {
        return mapper.toEnforcer(enforcerRepository.findById(enforcerId)
            .orElseThrow(() -> new EntityNotFoundException("Enforcer not found with id: " + enforcerId)));
    }

    @Override
    public EnforcersObject getEnforcerByCode(Short enforcerCode) {
        throw new EntityNotFoundException("Enforcer lookup by code is unavailable in Legacy mode");
    }

    @Override
    public List<EnforcersObject> searchEnforcers(EnforcersSearchCriteria criteria) {
        return mapper.toEnforcers(enforcerRepository.findAll(
            specs.findBySearchCriteria(mapper.toSearchDto(criteria)), Sort.by(AddressEntity_.NAME)));
    }

    @Override
    @Cacheable(cacheNames = "legacyEnforcerReferenceDataCache")
    public EnforcersReferenceDataResponse getReferenceData(@Nullable String filter) {
        List<EnforcersSummary> refData = mapper.toSummaries(enforcerRepository.findAll(
            specs.referenceDataFilter(Optional.ofNullable(filter)), Sort.by(AddressEntity_.NAME)));
        return EnforcersReferenceDataResponse.builder().count(refData.size()).refData(refData).build();
    }
}
