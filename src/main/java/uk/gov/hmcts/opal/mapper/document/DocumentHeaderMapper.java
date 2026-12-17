package uk.gov.hmcts.opal.mapper.document;

import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import uk.gov.hmcts.opal.documents.model.Header;
import uk.gov.hmcts.opal.entity.documentheader.DocumentHeaderEntity;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true))
public interface DocumentHeaderMapper {

    @Mapping(target = "unitName.en", source = "nameEn")
    @Mapping(target = "unitName.cy", source = "nameCy")
    @Mapping(target = "unitAddressLine1.en", source = "addressEn.addressLine1")
    @Mapping(target = "unitAddressLine1.cy", source = "addressCy.addressLine1")
    @Mapping(target = "unitAddressLine2.en", source = "addressEn.addressLine2")
    @Mapping(target = "unitAddressLine2.cy", source = "addressCy.addressLine2")
    @Mapping(target = "unitAddressLine3.en", source = "addressEn.addressLine3")
    @Mapping(target = "unitAddressLine3.cy", source = "addressCy.addressLine3")
    @Mapping(target = "unitAddressLine4.en", source = "addressEn.addressLine4")
    @Mapping(target = "unitAddressLine4.cy", source = "addressCy.addressLine4")
    @Mapping(target = "unitAddressLine5.en", source = "addressEn.addressLine5")
    @Mapping(target = "unitAddressLine5.cy", source = "addressCy.addressLine5")
    @Mapping(target = "unitPostcode", source = "postcode")
    @Mapping(target = "unitTelephoneNumber1", source = "telephone1")
    @Mapping(target = "unitTelephoneNumber2", source = "telephone2")
    @Mapping(target = "unitEmail", source = "emailAddress")
    Header toHeader(DocumentHeaderEntity entity);
}
