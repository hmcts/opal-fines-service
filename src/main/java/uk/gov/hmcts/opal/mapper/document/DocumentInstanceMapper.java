package uk.gov.hmcts.opal.mapper.document;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import uk.gov.hmcts.opal.documents.model.Document;
import uk.gov.hmcts.opal.entity.DocumentInstanceEntity;

@Mapper(componentModel = "spring")
public interface DocumentInstanceMapper {

    @Mapping(target = "generatedDate", source = "generatedAt")
    @Mapping(target = "downloadedDate", source = "downloadedAt")
    Document toDocument(DocumentInstanceEntity entity);
}
