package uk.gov.hmcts.opal.mapper.document;

import org.mapstruct.AfterMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import uk.gov.hmcts.opal.documents.model.DocumentImposition;
import uk.gov.hmcts.opal.documents.model.DocumentImposition.Creditor;
import uk.gov.hmcts.opal.documents.model.PDPLInformation;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorEntity;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true))
public interface DocumentImpositionMapper extends DocumentElementMapperSupport {

    @Mapping(target = "date", source = "source.imposedDate")
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "amount", source = "source.imposedAmount")
    @Mapping(target = "paid", source = "source.paidAmount")
    @Mapping(target = "balance", ignore = true)
    @Mapping(target = "offenceNumber", ignore = true)
    @Mapping(target = "offenceTitle", ignore = true)
    @Mapping(target = "creditor", ignore = true)
    DocumentImposition toImposition(ImpositionEntity source, PDPLInformation pdplInformation);


    @AfterMapping
    default void mapDerived(ImpositionEntity source, PDPLInformation pdplInformation,
        @MappingTarget DocumentImposition target) {
        if (source.getResult() != null) {
            target.setType(toLocalisedText(source.getResult().getResultTitle(), source.getResult().getResultTitleCy()));
        }
        target.setBalance(toBigDecimalOrZero(source.getImposedAmount())
            .add(toBigDecimalOrZero(source.getPaidAmount())));

        if (source.getOffenceId() == null) {
            target.setOffenceNumber(source.getOffenceCode());
            target.setOffenceTitle(
                toLocalisedText(source.getOffenceTitle())
            );
        } else {
            target.setOffenceNumber(source.getOffence().getCjsCode());
            target.setOffenceTitle(
                toLocalisedText(source.getOffence().getOffenceTitle(), source.getOffence().getOffenceTitleCy())
            );
        }

        CreditorAccountEntity creditorAccount = source.getCreditorAccount();
        if (creditorAccount.getCreditorAccountType().isMinorCreditor()) {
            target.setCreditor(toCreditor(creditorAccount.getMinorCreditorParty(), creditorAccount));
            pdplInformation.addMinorCreditorId(creditorAccount.getCreditorAccountId());
        } else {
            target.setCreditor(toCreditor(creditorAccount.getMajorCreditorOpal(), creditorAccount));
        }
    }

    @Mapping(target = "accountNumberSuffix", source = "creditorAccount.businessUnit.accountNumberSuffix")
    @Mapping(target = "name", source = "majorCreditor.name")
    @Mapping(target = "address.line1", source = "majorCreditor.addressLine1")
    @Mapping(target = "address.line2", source = "majorCreditor.addressLine2")
    @Mapping(target = "address.line3", source = "majorCreditor.addressLine3")
    @Mapping(target = "address.line4", source = "majorCreditor.addressLine4")
    @Mapping(target = "address.line5", source = "majorCreditor.addressLine5")
    @Mapping(target = "address.postcode", source = "majorCreditor.postcode")
    @Mapping(target = "bankSortCode", source = "creditorAccount.bankSortCode")
    @Mapping(target = "bankAccountNumber", source = "creditorAccount.bankAccountNumber")
    @Mapping(target = "bankAccountReference", source = "creditorAccount.bankAccountReference")
    Creditor toCreditor(MajorCreditorEntity majorCreditor, CreditorAccountEntity creditorAccount);


    @Mapping(target = "accountNumberSuffix", source = "creditorAccount.businessUnit.accountNumberSuffix")
    @Mapping(target = "name", source = "partyEntity.fullName")
    @Mapping(target = "address.line1", source = "partyEntity.addressLine1")
    @Mapping(target = "address.line2", source = "partyEntity.addressLine2")
    @Mapping(target = "address.line3", source = "partyEntity.addressLine3")
    @Mapping(target = "address.line4", source = "partyEntity.addressLine4")
    @Mapping(target = "address.line5", source = "partyEntity.addressLine5")
    @Mapping(target = "address.postcode", source = "partyEntity.postcode")
    @Mapping(target = "bankSortCode", source = "creditorAccount.bankSortCode")
    @Mapping(target = "bankAccountNumber", source = "creditorAccount.bankAccountNumber")
    @Mapping(target = "bankAccountReference", source = "creditorAccount.bankAccountReference")
    Creditor toCreditor(PartyEntity partyEntity, CreditorAccountEntity creditorAccount);
}
