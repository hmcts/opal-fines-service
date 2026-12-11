package uk.gov.hmcts.opal.service.legacy;


import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.service.ResultWelshParameters;
import uk.gov.hmcts.opal.service.iface.ResultsServiceInterface;
import uk.gov.hmcts.opal.dto.reference.ResultReferenceData;
import uk.gov.hmcts.opal.dto.search.ResultSearchDto;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.generated.model.GetResultByIdResponseResults;
import uk.gov.hmcts.opal.generated.model.ResultsRefDataResponse;
import uk.gov.hmcts.opal.mapper.ResultLegacyMapper;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.repository.jpa.ResultLegacySpecs;

@Service
@RequiredArgsConstructor
@Qualifier("legacyResultService")
public class LegacyResultService implements ResultsServiceInterface {

    private final ResultLegacyRepository resultRepository;
    private final ResultLegacyMapper resultMapper;
    private final ResultLegacySpecs resultSpecs;

    @Transactional(readOnly = true)
    public ResultLegacyEntity getResultById(String resultId) {
        return resultRepository.findById(resultId)
            .orElseThrow(() -> new EntityNotFoundException("'Result' not found with id: " + resultId));
    }

    @Transactional(readOnly = true)
    public ResultReferenceData getResultRefDataById(String resultId) {
        return resultMapper.toRefData(getResultById(resultId));
    }

    @Cacheable(value = "legacyResultsCache", key = "#root.method.name + '_' + #resultId + '_' + #includeWelsh")
    @Transactional(readOnly = true)
    public GetResultByIdResponseResults getResult(String resultId, boolean includeWelsh) {
        ResultLegacyEntity entity = resultRepository.findWithFullGraphByResultId(resultId)
            .orElseThrow(() -> new EntityNotFoundException("'Result' not found with id: " + resultId));

        GetResultByIdResponseResults result = resultMapper.toDto(entity);
        if (includeWelsh) {
            result.setResultParameters(ResultWelshParameters.addWelshResultParameters(result.getResultParameters()));
        }

        return result;
    }

    public ResultsRefDataResponse getResultsByIds(List<String> resultIds,
        Boolean active,
        Boolean manualEnforcement,
        Boolean generatesHearing,
        Boolean enforcement,
        Boolean enforcementOverride) {

        Sort idSort = Sort.by(Sort.Direction.ASC, "resultId");
        Optional<List<String>> resultIdsFilter = Optional.ofNullable(resultIds)
            .filter(ids -> ids.stream().anyMatch(id -> !id.isBlank()));

        Page<ResultLegacyEntity> page = resultRepository.findBy(
            resultSpecs.referenceDataByIds(resultIdsFilter, active, manualEnforcement, generatesHearing,
                enforcement,
                enforcementOverride),
            ffq -> ffq
                .sortBy(idSort)
                .page(Pageable.unpaged())
        );

        return resultMapper.toReferenceDataResponse(page.getContent());
    }

    public List<ResultLegacyEntity> searchResults(ResultSearchDto criteria) {
        Page<ResultLegacyEntity> page = resultRepository
            .findBy(
                resultSpecs.findBySearchCriteria(criteria),
                ffq -> ffq.page(Pageable.unpaged()));

        return page.getContent();
    }

    @Cacheable(cacheNames = "legacyResultReferenceDataCache", key = "#filter.orElse('noFilter')")
    public List<ResultReferenceData> getReferenceData(Optional<String> filter) {

        Sort nameSort = Sort.by(Sort.Direction.ASC, "resultTitle");

        Page<ResultLegacyEntity> page = resultRepository
            .findBy(
                resultSpecs.referenceDataFilter(filter),
                ffq -> ffq
                    .sortBy(nameSort)
                    .page(Pageable.unpaged()));

        return page.getContent().stream().map(resultMapper::toRefData).toList();
    }

}
