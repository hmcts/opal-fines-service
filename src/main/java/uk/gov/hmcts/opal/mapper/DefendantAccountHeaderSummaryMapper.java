package uk.gov.hmcts.opal.mapper;

import static uk.gov.hmcts.opal.util.AgeUtil.calculateAge;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.Period;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountHeaderViewEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountStatus;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.OriginatorType;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon.AccountStatusCodeEnum;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryCommon;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.AccountTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.DebtorTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.OriginatorTypeEnum;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentStateSummaryCommon;
import uk.gov.hmcts.opal.mapper.common.BusinessUnitSummaryMapper;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE,
    uses = BusinessUnitSummaryMapper.class)
public interface DefendantAccountHeaderSummaryMapper {

    @Mappings({
        @Mapping(target = "response.defendantAccountId"),
        @Mapping(target = "response.debtorType", source = "."),
        @Mapping(target = "response.isYouth", source = "birthDate"),
        @Mapping(target = "response.parentGuardianPartyId", source = "parentGuardianAccountPartyId"),
        @Mapping(target = "response.accountStatusReference", source = "accountStatus"),
        @Mapping(target = "response.businessUnitSummary", source = "."),
        @Mapping(target = "response.paymentStateSummary", source = "."),
        @Mapping(target = "response.partyDetails", source = "."),
        @Mapping(target = "response.accountNumber", source = "entity.accountNumber"),
        @Mapping(target = "response.accountType", source = "entity.accountType"),
        @Mapping(target = "response.defendantAccountPartyId", source = "entity.defendantAccountPartyId"),
        @Mapping(target = "response.fixedPenaltyTicketNumber", source = "entity.fixedPenaltyTicketNumber"),
        @Mapping(target = "response.originatorType", source = "entity.originatorType"),
        @Mapping(target = "response.originatorName", source = "entity.originatorName"),
        @Mapping(target = "response.collectionOrder", source = "entity.collectionOrder"),
        @Mapping(target = "response.prosecutorCaseReference", source = "entity.prosecutorCaseReference"),
        @Mapping(target = "response.hasConsolidatedAccounts"),
        @Mapping(target = "response.allowWriteoffs", source = ".", qualifiedByName = "toAllowWriteoffs"),
    })
    DefendantAccountHeaderSummary toDto(DefendantAccountHeaderViewEntity entity,
                                        @Context WriteOffFeature writeOffFeature,
                                        @Context boolean welshLanguageEnabled);

    @Named("toAllowWriteoffs")
    default Boolean toAllowWriteoffs(DefendantAccountHeaderViewEntity entity,
                                    @Context WriteOffFeature writeOffFeature) {
        return writeOffFeature.enabled() ? Boolean.TRUE.equals(entity.getAllowWriteoffs()) : null;
    }

    @Mapping(target = "welshSpeaking", source = "welshLanguage", qualifiedByName = "toHeaderWelshSpeaking")
    BusinessUnitSummaryCommon toBusinessUnitSummary(DefendantAccountHeaderViewEntity entity,
                                                     @Context boolean welshLanguageEnabled);

    @Mapping(target = "imposedAmount", source = "imposed")
    @Mapping(target = "arrearsAmount", source = "arrears")
    @Mapping(target = "paidAmount", source = "paid")
    @Mapping(target = "accountBalance", source = ".")
    PaymentStateSummaryCommon toPaymentStateSummary(DefendantAccountHeaderViewEntity entity);

    default BigDecimal toBalance(DefendantAccountHeaderViewEntity entity) {
        if (entity.getImposed() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal paidAmount = toZeroIfNull(entity.getPaid());
        if (entity.getImposed().compareTo(BigDecimal.ZERO) > 0) {
            return entity.getImposed().subtract(paidAmount);
        }
        return entity.getImposed().add(paidAmount);
    }

    default AccountStatusReferenceCommon toAccountStatusReference(DefendantAccountStatus status) {
        if (status == null) {
            return null;
        }
        return AccountStatusReferenceCommon.builder()
            .accountStatusCode(AccountStatusCodeEnum.fromValue(status.getCode()))
            .accountStatusDisplayName(status.getDisplayName())
            .build();
    }

    default PartyDetailsCommon toPartyDetails(DefendantAccountHeaderViewEntity entity) {
        boolean isOrganisation = Boolean.TRUE.equals(entity.getOrganisation());

        return PartyDetailsCommon.builder()
            .partyId(entity.getPartyId() == null ? null : String.valueOf(entity.getPartyId()))
            .organisationFlag(entity.getOrganisation())
            .organisationDetails(
                isOrganisation
                    ? OrganisationDetailsCommon.builder()
                    .organisationName(entity.getOrganisationName())
                    .organisationAliases(null)
                    .build()
                    : null
            )
            .individualDetails(
                !isOrganisation
                    ? IndividualDetailsCommon.builder()
                    .title(entity.getTitle())
                    .forenames(entity.getFirstnames())
                    .surname(entity.getSurname())
                    .dateOfBirth(entity.getBirthDate() != null ? entity.getBirthDate().toString() : null)
                    .age(entity.getBirthDate() != null ? String.valueOf(calculateAge(entity.getBirthDate())) : null)
                    .nationalInsuranceNumber(null)
                    .individualAliases(null)
                    .build()
                    : null
            )
            .build();
    }

    default DebtorTypeEnum resolveDebtorType(DefendantAccountHeaderViewEntity entity) {
        if (entity.getDebtorType() != null) {
            return DebtorTypeEnum.fromValue(entity.getDebtorType());
        }
        return Boolean.TRUE.equals(entity.getHasParentGuardian()) ? DebtorTypeEnum.PARENT_GUARDIAN
            : DebtorTypeEnum.DEFENDANT;
    }

    default AccountTypeEnum toAccountTypeLabel(DefendantAccountType accountType) {
        return accountType == null ? null : AccountTypeEnum.fromValue(accountType.getLabel());
    }

    default OriginatorTypeEnum toOriginatorTypeLabel(OriginatorType originatorType) {
        return originatorType == null ? null : OriginatorTypeEnum.fromValue(originatorType.getLabel());
    }

    default BigDecimal toZeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    default boolean isYouth(LocalDate birthDate) {
        return birthDate != null && Period.between(birthDate, LocalDate.now()).getYears() < 18;
    }

    default BigInteger toVersion(Long version) {
        return version == null ? null : BigInteger.valueOf(version);
    }

    record WriteOffFeature(boolean enabled) {
    }
}
