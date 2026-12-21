package uk.gov.hmcts.opal.mapper.document;

import java.util.List;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import uk.gov.hmcts.opal.documents.model.Debtor;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.AliasEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;

@Mapper(componentModel = "spring",
    builder = @org.mapstruct.Builder(disableBuilder = true))
public interface DocumentDebtorMapper extends DocumentElementMapperSupport {


    @Mapping(target = "organisation", source = "debtorPartyEntity.organisation")
    @Mapping(target = "name.title", source = "debtorPartyEntity.title")
    @Mapping(target = "name.forenames", source = "debtorPartyEntity.forenames")
    @Mapping(target = "name.surname", source = "debtorPartyEntity.surname")
    @Mapping(target = "name.organisationName", source = "debtorPartyEntity.organisationName")
    @Mapping(target = "address.line1", source = "debtorPartyEntity.addressLine1")
    @Mapping(target = "address.line2", source = "debtorPartyEntity.addressLine2")
    @Mapping(target = "address.line3", source = "debtorPartyEntity.addressLine3")
    @Mapping(target = "address.line4", source = "debtorPartyEntity.addressLine4")
    @Mapping(target = "address.line5", source = "debtorPartyEntity.addressLine5")
    @Mapping(target = "address.postcode", source = "debtorPartyEntity.postcode")
    @Mapping(target = "birthDate", source = "debtorPartyEntity.birthDate")
    @Mapping(target = "niNumber", source = "debtorPartyEntity.niNumber")
    @Mapping(target = "employer.name", source = "debtorDetailEntity.employerName")
    @Mapping(target = "employer.address.line1", source = "debtorDetailEntity.employerAddressLine1")
    @Mapping(target = "employer.address.line2", source = "debtorDetailEntity.employerAddressLine2")
    @Mapping(target = "employer.address.line3", source = "debtorDetailEntity.employerAddressLine3")
    @Mapping(target = "employer.address.line4", source = "debtorDetailEntity.employerAddressLine4")
    @Mapping(target = "employer.address.line5", source = "debtorDetailEntity.employerAddressLine5")
    @Mapping(target = "employer.address.postcode", source = "debtorDetailEntity.employerPostcode")
    @Mapping(target = "employer.employeeNumber", source = "debtorDetailEntity.employeeReference")
    @Mapping(target = "vehicleMake", source = "debtorDetailEntity.vehicleMake")
    @Mapping(target = "vehicleRegistration", source = "debtorDetailEntity.vehicleRegistration")

    @Mapping(target = "telephoneHome", source = "debtorPartyEntity.homeTelephoneNumber")
    @Mapping(target = "telephoneMobile", source = "debtorPartyEntity.mobileTelephoneNumber")
    @Mapping(target = "telephoneBusiness", source = "debtorPartyEntity.workTelephoneNumber")
    @Mapping(target = "email1", source = "debtorPartyEntity.primaryEmailAddress")
    @Mapping(target = "email2", source = "debtorPartyEntity.secondaryEmailAddress")

    @Mapping(target = "aliasName1", ignore = true)//Populated in @AfterMapping
    @Mapping(target = "aliasName2", ignore = true)//Populated in @AfterMapping
    @Mapping(target = "aliasName3", ignore = true)//Populated in @AfterMapping
    @Mapping(target = "aliasName4", ignore = true)//Populated in @AfterMapping
    @Mapping(target = "aliasName5", ignore = true)//Populated in @AfterMapping
    @Mapping(target = "defendant.name.title", source = "defendantPartyEntity.title")
    @Mapping(target = "defendant.name.forenames", source = "defendantPartyEntity.forenames")
    @Mapping(target = "defendant.name.surname", source = "defendantPartyEntity.surname")
    @Mapping(target = "defendant.organisationName", source = "defendantPartyEntity.organisationName")
    @Mapping(target = "defendant.birthDate", source = "defendantPartyEntity.birthDate")
    @Mapping(target = "defendant.debtor", ignore = true)
        //Populated in @AfterMapping
    Debtor toDebtor(
        DefendantAccountEntity defendantAccountEntity,
        PartyEntity debtorPartyEntity,
        DebtorDetailEntity debtorDetailEntity,
        PartyEntity defendantPartyEntity,
        PDPLInformation pdplInformation
    );

    @AfterMapping
    default void mapDerived(
        DefendantAccountEntity defendantAccountEntity,
        PartyEntity debtorPartyEntity,
        DebtorDetailEntity debtorDetailEntity,
        PartyEntity defendantPartyEntity,
        PDPLInformation pdplInformation,
        @MappingTarget Debtor target) {

        boolean defendantIsDebtor = defendantPartyEntity.getPartyId().equals(debtorPartyEntity.getPartyId());
        target.getDefendant().setDebtor(defendantIsDebtor);

        List<AliasEntity> aliasEntityList = debtorPartyEntity.getAliasEntities();
        //Map to index equal to sequence number
        aliasEntityList.stream()
            .filter(aliasEntity -> aliasEntity.getSequenceNumber() != null)
            .forEach(aliasEntity -> {
                switch (aliasEntity.getSequenceNumber()) {
                    case 1 -> target.setAliasName1(aliasEntity.getFullName());
                    case 2 -> target.setAliasName2(aliasEntity.getFullName());
                    case 3 -> target.setAliasName3(aliasEntity.getFullName());
                    case 4 -> target.setAliasName4(aliasEntity.getFullName());
                    case 5 -> target.setAliasName5(aliasEntity.getFullName());
                }
            });

        pdplInformation.addDefendantAccountId(defendantAccountEntity.getId());
        //If defendant is not debtor then debtor must be parent/guardian of defendant,
        // so add debtor party id to pdplInformation
        if (!target.isOrganisation() && !defendantIsDebtor) {
            pdplInformation.addParentGuardianPartyId(debtorDetailEntity.getPartyId());
        }
    }
}
