package uk.gov.hmcts.opal.mapper;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapping;
import uk.gov.hmcts.opal.dto.search.EnforcerSearchDto;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.generated.model.EnforcersSummary;

@Mapper(componentModel = "spring")
public interface OpalEnforcerMapper {

    @Mapping(target = "enforcerId", ignore = true)
    @Mapping(target = "businessUnitId", ignore = true)
    EnforcersObject toEnforcer(OpalEnforcerEntity entity);

    List<EnforcersObject> toEnforcers(List<OpalEnforcerEntity> entities);

    @Mapping(target = "enforcerId", ignore = true)
    EnforcersSummary toSummary(OpalEnforcerEntity entity);

    List<EnforcersSummary> toSummaries(List<OpalEnforcerEntity> entities);

    @BeanMapping(builder = @Builder(disableBuilder = true))
    EnforcerSearchDto toSearchDto(EnforcersSearchCriteria criteria);
}
