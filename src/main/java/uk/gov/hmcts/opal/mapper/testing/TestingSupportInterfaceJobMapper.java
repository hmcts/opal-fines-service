package uk.gov.hmcts.opal.mapper.testing;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import uk.gov.hmcts.opal.entity.InterfaceJobEntity;
import uk.gov.hmcts.opal.generated.model.InterfaceJobsCreateResponseItemTestingSupport;

@Mapper(componentModel = "spring")
public interface TestingSupportInterfaceJobMapper {
    @Mapping(target = "interfaceFileId", source = "interfaceJob", qualifiedByName = "getInterfaceFileId")
    InterfaceJobsCreateResponseItemTestingSupport toCreateResponseItem(InterfaceJobEntity interfaceJob);


    @Named("getInterfaceFileId")
    default Long getInterfaceFileId(InterfaceJobEntity interfaceJob) {
        return interfaceJob.getInterfaceFile().isPresent()
            ? interfaceJob.getInterfaceFile().get().getInterfaceFileId() : null;
    }
}
