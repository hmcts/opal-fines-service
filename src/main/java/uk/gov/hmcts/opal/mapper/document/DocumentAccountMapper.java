package uk.gov.hmcts.opal.mapper.document;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.entity.AccountTransferEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;

@Mapper(componentModel = "spring")
public interface DocumentAccountMapper {

    @Mapping(target = "buName", source = "account.businessUnit.businessUnitName")
    @Mapping(target = "buId", source = "account.businessUnit.businessUnitId")
    @Mapping(target = "buCode", source = "account.businessUnit.businessUnitCode")
    @Mapping(target = "accountNumber", source = "account.accountNumber")
    @Mapping(target = "accountNumberSuffix", source = "account.businessUnit.accountNumberSuffix")
    @Mapping(target = "balance", source = "account.accountBalance")
    @Mapping(target = "notes1", source = "account.accountNote1")
    @Mapping(target = "notes2", source = "account.accountNote2")
    @Mapping(target = "notes3", source = "account.accountNote3")
    @Mapping(target = "suspendedCommittalDate", source = "account.suspendedCommittalDate")
    @Mapping(target = "imposedHearingDate", source = "account.imposedHearingDate")
    @Mapping(target = "prosecutorCaseReference", source = "account.prosecutorCaseReference")
    @Mapping(target = "amountImposed", source = "account.amountImposed")
    @Mapping(target = "amountPaid", source = "account.amountPaid")
    @Mapping(target = "documentLanguagePreference", source = "debtorDetail.documentLanguage.code")
    @Mapping(target = "documentHearingPreference", source = "debtorDetail.hearingLanguage.code")
    @Mapping(target = "dateOfTransfer", source = "account.accountTransfers", qualifiedByName = "latestTransferDate")
    Account toAccount(DefendantAccountEntity account, DebtorDetailEntity debtorDetail);

    @Named("latestTransferDate")
    default LocalDate latestTransferDate(List<AccountTransferEntity> transfers) {
        if (transfers == null) {
            return null;
        }
        return transfers.stream()
            .map(AccountTransferEntity::getInitiatedDate)
            .filter(Objects::nonNull)
            .max(Comparator.naturalOrder())
            .map(LocalDateTime::toLocalDate)
            .orElse(null);
    }
}
