package uk.gov.hmcts.opal.mapper.till;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.openapitools.jackson.nullable.JsonNullable;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ValueMapping;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DestinationType;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.PaymentMethod;
import uk.gov.hmcts.opal.entity.PaymentReceivedFrom;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.TransferSource;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.generated.model.TillsCreateAdditionalInformation;
import uk.gov.hmcts.opal.generated.model.TillsCreatePayerDetails;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentDetails;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentIn;

@Mapper(componentModel = "spring")
public interface CreateTillMapper {

    @ValueMapping(source = "NOTES_COINS", target = "NC")
    @ValueMapping(source = "CHEQUE", target = "CQ")
    @ValueMapping(source = "CREDITOR_TRANSFER", target = "CT")
    @ValueMapping(source = "POSTAL_ORDER", target = "PO")
    PaymentMethod toPaymentMethod(TillsCreatePaymentDetails.MethodEnum method);

    @ValueMapping(source = "FINES", target = "F")
    @ValueMapping(source = "SUSPENSE", target = "S")
    @ValueMapping(source = "COURT_FEE", target = "C")
    DestinationType toDestinationType(TillsCreatePaymentDetails.DestinationTypeEnum destinationType);

    PaymentReceivedFrom toPaymentReceivedFrom(
        TillsCreatePaymentDetails.AdditionalInformationEnum additionalInformation);

    TransferSource toTransferSource(TillsCreateAdditionalInformation.TransferSourceEnum transferSource);

    @Mapping(target = "tillId", ignore = true)
    @Mapping(target = "status", constant = "Created")
    @Mapping(target = "autoPayment", constant = "false")
    @Mapping(target = "source", ignore = true)
    @Mapping(target = "interfaceFile", ignore = true)
    @Mapping(target = "paymentInEntities", ignore = true)
    TillEntity toTillEntity(BusinessUnitEntity businessUnit, String ownedBy, String ownedByName, Short tillNumber,
                            BigDecimal totalAmount, Short paymentsCount, LocalDateTime createdDate);

    @Mapping(target = "paymentInId", ignore = true)
    @Mapping(target = "tillEntity", source = "till")
    @Mapping(target = "paymentAmount", source = "requestPayment.paymentDetails.amount")
    @Mapping(target = "paymentMethod", source = "requestPayment.paymentDetails.method")
    @Mapping(target = "destinationType", source = "requestPayment.paymentDetails.destinationType")
    @Mapping(target = "allocationType", source = "requestPayment.paymentDetails.allocationType",
        qualifiedByName = "unwrapJsonNullableString")
    @Mapping(target = "thirdPartyPayerName", source = "requestPayment.paymentDetails.thirdPartyPayerName")
    @Mapping(target = "additionalInformation", source = "additionalInformation")
    @Mapping(target = "receipt", ignore = true)
    @Mapping(target = "allocated", ignore = true)
    @Mapping(target = "autoPayment", constant = "false")
    PaymentInEntity toPaymentIn(TillsCreatePaymentIn requestPayment, TillEntity till, LocalDateTime paymentDate,
                                String additionalInformation, AssociatedRecordType associatedRecordType,
                                String associatedRecordId);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "organisation", constant = "false")
    @Mapping(target = "organisationName", expression = "java(null)")
    @Mapping(target = "forenames", source = "individual.forenames", qualifiedByName = "trimToNull")
    @Mapping(target = "surname", source = "individual.surname", qualifiedByName = "trimToNull")
    @Mapping(target = "title", source = "individual.title", qualifiedByName = "trimToNull")
    @Mapping(target = "addressLine1", source = "addressLine1", qualifiedByName = "trimToNull")
    @Mapping(target = "addressLine2", source = "addressLine2", qualifiedByName = "trimToNull")
    @Mapping(target = "addressLine3", source = "addressLine3", qualifiedByName = "trimToNull")
    @Mapping(target = "postcode", source = "postcode", qualifiedByName = "trimToNull")
    PartyEntity toIndividualParty(TillsCreatePayerDetails payerDetails);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "organisation", constant = "true")
    @Mapping(target = "organisationName", source = "organisation.organisationName", qualifiedByName = "trimToNull")
    @Mapping(target = "forenames", expression = "java(null)")
    @Mapping(target = "surname", expression = "java(null)")
    @Mapping(target = "title", expression = "java(null)")
    @Mapping(target = "addressLine1", source = "addressLine1", qualifiedByName = "trimToNull")
    @Mapping(target = "addressLine2", source = "addressLine2", qualifiedByName = "trimToNull")
    @Mapping(target = "addressLine3", source = "addressLine3", qualifiedByName = "trimToNull")
    @Mapping(target = "postcode", source = "postcode", qualifiedByName = "trimToNull")
    PartyEntity toOrganisationParty(TillsCreatePayerDetails payerDetails);

    @Named("trimToNull")
    default String text(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Named("unwrapJsonNullableString")
    default String unwrapJsonNullableString(JsonNullable<String> value) {
        if (value == null || !value.isPresent()) {
            return null;
        }
        return value.get();
    }
}
