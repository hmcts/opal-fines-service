package uk.gov.hmcts.opal.mapper;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapping;
import uk.gov.hmcts.opal.dto.search.EnforcerSearchDto;
import uk.gov.hmcts.opal.entity.EnforcerLegacyEntity;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.generated.model.EnforcersSummary;

@Mapper(componentModel = "spring")
public interface LegacyEnforcerMapper {

    @Mapping(target = "addressLine4", ignore = true)
    @Mapping(target = "addressLine5", ignore = true)
    @Mapping(target = "addressLine4Cy", ignore = true)
    @Mapping(target = "addressLine5Cy", ignore = true)
    @Mapping(target = "businessUnitId", source = "businessUnit.businessUnitId")
    EnforcersObject toEnforcer(EnforcerLegacyEntity entity);

    List<EnforcersObject> toEnforcers(List<EnforcerLegacyEntity> entities);

    EnforcersSummary toSummary(EnforcerLegacyEntity entity);

    List<EnforcersSummary> toSummaries(List<EnforcerLegacyEntity> entities);

    @BeanMapping(builder = @Builder(disableBuilder = true))
    EnforcerSearchDto toSearchDto(EnforcersSearchCriteria criteria);
}
