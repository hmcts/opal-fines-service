package uk.gov.hmcts.opal.service.legacy;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.PrisonLegacyEntity_;
import uk.gov.hmcts.opal.generated.model.PrisonsPrisonSummary;
import uk.gov.hmcts.opal.generated.model.PrisonsReferenceDataResponse;
import uk.gov.hmcts.opal.repository.PrisonLegacyRepository;

@Service
@RequiredArgsConstructor
public class LegacyPrisonService {

    private final PrisonLegacyRepository prisonRepository;

    @Transactional(readOnly = true)
    public PrisonsReferenceDataResponse getPrisonsRefData(@Nullable Short businessUnit) {
        Sort sort = Sort.by(Sort.Order.asc(PrisonLegacyEntity_.NAME).ignoreCase(),
            Sort.Order.asc(PrisonLegacyEntity_.PRISON_ID));
        List<PrisonLegacyRepository.Summary> rows = businessUnit == null
            ? prisonRepository.findAllBy(sort)
            : prisonRepository.findAllByBusinessUnit_BusinessUnitId(businessUnit, sort);
        List<PrisonsPrisonSummary> prisons = rows.stream()
            .map(row -> PrisonsPrisonSummary.builder().prisonId(row.getPrisonId()).name(row.getName()).build())
            .toList();
        return PrisonsReferenceDataResponse.builder().count(prisons.size()).prisons(prisons).build();
    }
}
