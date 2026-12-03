package uk.gov.hmcts.opal.mapper;

import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.openapitools.jackson.nullable.JsonNullable;
import uk.gov.hmcts.opal.entity.OpalWriteOffCategory;
import uk.gov.hmcts.opal.entity.OpalWriteOffCodeEntity;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesCategory;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesEntry;
import uk.gov.hmcts.opal.mapper.helper.JsonNullableMapperHelper;

@Mapper(componentModel = "spring", uses = JsonNullableMapperHelper.class, builder = @Builder(disableBuilder = true))
public interface WriteOffCodesMapper {

    @Mapping(target = "reasonDescription", qualifiedByName = "toJsonNullable")
    @Mapping(target = "category", qualifiedByName = "toNullableCategory")
    WriteOffCodesEntry toEntry(OpalWriteOffCodeEntity entity);

    OpalWriteOffCategory toPersistenceCategory(WriteOffCodesCategory category);

    @Nullable WriteOffCodesCategory toApiCategory(@Nullable OpalWriteOffCategory category);

    @Named("toNullableCategory")
    default JsonNullable<WriteOffCodesCategory> toNullableCategory(@Nullable OpalWriteOffCategory category) {
        return JsonNullable.of(toApiCategory(category));
    }
}
