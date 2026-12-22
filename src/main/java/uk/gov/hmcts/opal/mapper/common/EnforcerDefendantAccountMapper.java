package uk.gov.hmcts.opal.mapper.common;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.generated.model.EnforcerDefendantAccount;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface EnforcerDefendantAccountMapper {

    @Mapping(target = "enforcerId", ignore = true)
    EnforcerDefendantAccount toDto(OpalEnforcerEntity entity);
}
