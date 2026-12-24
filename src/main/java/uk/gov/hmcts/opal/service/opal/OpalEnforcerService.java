package uk.gov.hmcts.opal.service.opal;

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
import uk.gov.hmcts.opal.mapper.OpalEnforcerMapper;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;
import uk.gov.hmcts.opal.repository.jpa.OpalEnforcerSpecs;
import uk.gov.hmcts.opal.service.iface.EnforcerServiceInterface;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OpalEnforcerService implements EnforcerServiceInterface {

    private final OpalEnforcerRepository enforcerRepository;
    private final OpalEnforcerMapper mapper;
    private final OpalEnforcerSpecs specs = new OpalEnforcerSpecs();

    @Override
    public EnforcersObject getEnforcerByCode(Short enforcerCode) {
        return mapper.toEnforcer(enforcerRepository.findById(enforcerCode)
            .orElseThrow(() -> new EntityNotFoundException("Enforcer not found with code: " + enforcerCode)));
    }

    @Override
    public EnforcersObject getEnforcerById(Long enforcerId) {
        throw new EntityNotFoundException("Enforcer lookup by id is unavailable in Opal mode");
    }

    @Override
    public List<EnforcersObject> searchEnforcers(EnforcersSearchCriteria criteria) {
        return mapper.toEnforcers(enforcerRepository.findAll(
            specs.findBySearchCriteria(mapper.toSearchDto(criteria)), Sort.by(AddressEntity_.NAME)));
    }

    @Override
    @Cacheable(cacheNames = "opalEnforcerReferenceDataCache")
    public EnforcersReferenceDataResponse getReferenceData(@Nullable String filter) {
        List<EnforcersSummary> refData = mapper.toSummaries(enforcerRepository.findAll(
            specs.referenceDataFilter(Optional.ofNullable(filter)), Sort.by(AddressEntity_.NAME)));
        return EnforcersReferenceDataResponse.builder().count(refData.size()).refData(refData).build();
    }
}
