package uk.gov.hmcts.opal.service.opal;

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.OpalWriteOffCodeEntity;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesCategory;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesResponse;
import uk.gov.hmcts.opal.mapper.WriteOffCodesMapper;
import uk.gov.hmcts.opal.repository.OpalWriteOffCodeRepository;

@Service
@RequiredArgsConstructor
public class OpalWriteOffCodesService {

    private final OpalWriteOffCodeRepository repository;
    private final WriteOffCodesMapper mapper;

    @Transactional(readOnly = true)
    public WriteOffCodesResponse getWriteOffCodes(@Nullable List<WriteOffCodesCategory> categories) {
        List<OpalWriteOffCodeEntity> entries = categories == null
            ? repository.findAllByOrderByWriteOffCodeIdAsc()
            : repository.findByCategoryInOrderByWriteOffCodeIdAsc(
                categories.stream().map(mapper::toPersistenceCategory).collect(Collectors.toSet()));

        return new WriteOffCodesResponse().writeOffCodes(entries.stream().map(mapper::toEntry).toList());
    }
}
