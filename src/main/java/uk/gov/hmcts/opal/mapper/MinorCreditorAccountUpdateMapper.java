package uk.gov.hmcts.opal.mapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;

@Mapper(componentModel = "spring")
public interface MinorCreditorAccountUpdateMapper {

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "organisation", source = "organisationFlag")
    @Mapping(target = "organisationName", source = "organisationDetails.organisationName")
    @Mapping(target = "title", source = "individualDetails.title")
    @Mapping(target = "forenames", source = "individualDetails.forenames")
    @Mapping(target = "surname", source = "individualDetails.surname")
    @Mapping(target = "birthDate", source = "individualDetails.dateOfBirth",
        qualifiedByName = "parseBirthDate")
    @Mapping(target = "age", source = "individualDetails.age", qualifiedByName = "parseAge")
    @Mapping(target = "niNumber", source = "individualDetails.nationalInsuranceNumber")
    void updatePartyDetails(PartyDetailsCommon partyDetails, @MappingTarget PartyEntity party);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "addressLine1", source = "addressLine1")
    @Mapping(target = "addressLine2", source = "addressLine2")
    @Mapping(target = "addressLine3", source = "addressLine3")
    @Mapping(target = "addressLine4", source = "addressLine4")
    @Mapping(target = "addressLine5", source = "addressLine5")
    @Mapping(target = "postcode", source = "postcode")
    void updateAddress(AddressDetailsCommon address, @MappingTarget PartyEntity party);

    @AfterMapping
    default void clearUnusedDetails(PartyDetailsCommon partyDetails, @MappingTarget PartyEntity party) {
        if (Boolean.TRUE.equals(partyDetails.getOrganisationFlag())) {
            party.setTitle(null);
            party.setForenames(null);
            party.setSurname(null);
            party.setBirthDate(null);
            party.setAge(null);
            party.setNiNumber(null);
        } else {
            party.setOrganisationName(null);
        }
    }

    @Named("parseBirthDate")
    default LocalDate parseBirthDate(String dateOfBirth) {
        if (dateOfBirth == null || dateOfBirth.isBlank()) {
            return null;
        }

        try {
            return LocalDate.parse(dateOfBirth);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid individual_details.date_of_birth format", ex);
        }
    }

    @Named("parseAge")
    default Short parseAge(String age) {
        if (age == null || age.isBlank()) {
            return null;
        }

        try {
            return Short.valueOf(age);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid individual_details.age format", ex);
        }
    }
}
