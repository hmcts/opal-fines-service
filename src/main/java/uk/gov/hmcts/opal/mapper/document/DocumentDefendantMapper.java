package uk.gov.hmcts.opal.mapper.document;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import uk.gov.hmcts.opal.documents.model.Defendant;
import uk.gov.hmcts.opal.entity.PartyEntity;

@Mapper(componentModel = "spring")
public interface DocumentDefendantMapper {

    @Mapping(target = "organisation", source = "organisation")
    @Mapping(target = "name.title", source = "title")
    @Mapping(target = "name.forenames", source = "forenames")
    @Mapping(target = "name.surname", source = "surname")
    @Mapping(target = "name.organisationName", source = "organisationName")
    @Mapping(target = "address.line1", source = "addressLine1")
    @Mapping(target = "address.line2", source = "addressLine2")
    @Mapping(target = "address.line3", source = "addressLine3")
    @Mapping(target = "address.line4", source = "addressLine4")
    @Mapping(target = "address.line5", source = "addressLine5")
    @Mapping(target = "address.postcode", source = "postcode")
    @Mapping(target = "dateOfBirth", source = "birthDate")
    Defendant toDefendant(PartyEntity defendantParty);
}
