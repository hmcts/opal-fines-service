package uk.gov.hmcts.opal.mapper.document;

import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;

@Mapper(componentModel = "spring")
public interface DocumentAccountMapper extends DocumentElementMapperSupport {


    @Mapping(target = "buName", source = "source.creditorAccount.businessUnit.businessUnitName")
    @Mapping(target = "buId", source = "creditorAccount.businessUnit.businessUnitId")
    @Mapping(target = "buCode", source = "creditorAccount.businessUnit.businessUnitCode")
    @Mapping(target = "number", source = "creditorAccount.accountNumber")
    @Mapping(target = "balance", ignore = true)
    @Mapping(target = "amountImposed", source = "source.imposedAmount")
    @Mapping(target = "amountPaid", source = "source.paidAmount")
    @Mapping(target = "suspendedCommittalDate", ignore = true)
    @Mapping(target = "prosecutorCaseReference", ignore = true)
    @Mapping(target = "notes3", ignore = true)
    @Mapping(target = "notes2", ignore = true)
    @Mapping(target = "notes1", ignore = true)
    @Mapping(target = "imposedHearingDate", ignore = true)
    @Mapping(target = "documentLanguagePreference", ignore = true)
    @Mapping(target = "documentHearingPreference", ignore = true)
    @Mapping(target = "dateOfTransfer", ignore = true)
    Account toAccount(ImpositionEntity source);

    @AfterMapping
    default void mapDerived(ImpositionEntity source, @MappingTarget Account target) {
        target.setBalance(toBigDecimalOrZero(source.getImposedAmount())
            .add(toBigDecimalOrZero(source.getPaidAmount())));
    }
}
