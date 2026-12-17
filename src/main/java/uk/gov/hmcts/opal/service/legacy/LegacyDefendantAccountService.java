package uk.gov.hmcts.opal.service.legacy;

import static uk.gov.hmcts.opal.service.legacy.LegacyDefendantAccountBuilders.toEnforcementStatusResponse;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.legacy.config.LegacyGatewayProperties;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService;
import uk.gov.hmcts.opal.common.legacy.service.GatewayService.Response;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.dto.EnforcementStatus;
import uk.gov.hmcts.opal.dto.GetDefendantAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.dto.GetDefendantAccountConsolidatedAccountsResult;
import uk.gov.hmcts.opal.dto.GetDefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.dto.PaymentTerms;
import uk.gov.hmcts.opal.dto.PostedDetails;
import uk.gov.hmcts.opal.dto.ResultResponse;
import uk.gov.hmcts.opal.dto.UpdateDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.UpdateDefendantAccountResponse;
import uk.gov.hmcts.opal.dto.common.InstalmentPeriod;
import uk.gov.hmcts.opal.dto.common.PaymentTermsType;
import uk.gov.hmcts.opal.dto.history.DefendantAccountHistoryFilter;
import uk.gov.hmcts.opal.dto.history.DefendantAccountHistoryResponse;
import uk.gov.hmcts.opal.dto.history.HistoryItemType;
import uk.gov.hmcts.opal.dto.legacy.AddressDetailsLegacy;
import uk.gov.hmcts.opal.dto.legacy.GetDefendantAccountHistoryLegacyRequest;
import uk.gov.hmcts.opal.dto.legacy.GetDefendantAccountHistoryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyDefendantAccountSearchCriteria;
import uk.gov.hmcts.opal.dto.legacy.LegacyDefendantAccountsSearchResults;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountConsolidatedAccountsResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountEnforcementStatusResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountEnforcementStatusResponse.EnforcementAction;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountPaymentTermsResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyInstalmentPeriod;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTerms;
import uk.gov.hmcts.opal.dto.legacy.LegacyPaymentTermsType;
import uk.gov.hmcts.opal.dto.legacy.LegacyPostedDetails;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateDefendantAccountRequest;
import uk.gov.hmcts.opal.dto.legacy.LegacyUpdateDefendantAccountResponse;
import uk.gov.hmcts.opal.dto.legacy.ResultResponsesLegacy;
import uk.gov.hmcts.opal.dto.legacy.common.CourtReference;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyLjaReference;
import uk.gov.hmcts.opal.dto.legacy.common.ResultReference;
import uk.gov.hmcts.opal.dto.search.AccountSearchDto;
import uk.gov.hmcts.opal.dto.search.DefendantAccountSearchResultsDto;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.exception.DefendantAccountNotFoundException;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon;
import uk.gov.hmcts.opal.generated.model.AccountStatusReferenceCommon.AccountStatusCodeEnum;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.AtAGlanceResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryCommon;
import uk.gov.hmcts.opal.generated.model.CommentsAndNotesCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementOverrideCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementOverrideResultReferenceCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcementStatusSummaryCommonStrict;
import uk.gov.hmcts.opal.generated.model.EnforcerReferenceCommonStrict;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.AccountTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.DebtorTypeEnum;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response.OriginatorTypeEnum;
import uk.gov.hmcts.opal.generated.model.IndividualAliasCommon;
import uk.gov.hmcts.opal.generated.model.IndividualAliasCommonStrict;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.InstalmentPeriodCommonStrict;
import uk.gov.hmcts.opal.generated.model.LanguagePreferenceCommonStrict;
import uk.gov.hmcts.opal.generated.model.LanguagePreferencesCommonStrict;
import uk.gov.hmcts.opal.generated.model.LastEnforcementActionCommonStrict;
import uk.gov.hmcts.opal.generated.model.LjaReferenceCommonStrict;
import uk.gov.hmcts.opal.generated.model.OrganisationAliasCommon;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommon;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.PaymentStateSummaryCommon;
import uk.gov.hmcts.opal.generated.model.PaymentTermsSummaryCommonStrict;
import uk.gov.hmcts.opal.generated.model.PaymentTermsTypeCommonStrict;
import uk.gov.hmcts.opal.mapper.legacy.DefendantAccountHistoryLegacyResponseMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyConsolidatedAccountMapper;
import uk.gov.hmcts.opal.mapper.legacy.LegacyUpdateDefendantAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.request.UpdateDefendantAccountRequestMapper;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.repository.jpa.SpecificationUtils;
import uk.gov.hmcts.opal.service.iface.DefendantAccountServiceInterface;
import uk.gov.hmcts.opal.service.opal.CourtService;
import uk.gov.hmcts.opal.service.opal.history.HistoryItemOrderingService;
import uk.gov.hmcts.opal.util.FeatureFlags;

@Service
@RequiredArgsConstructor
@Slf4j(topic = "opal.LegacyDefendantAccountService")
public class LegacyDefendantAccountService implements DefendantAccountServiceInterface {

    public static final String GET_HEADER_SUMMARY = "getDefendantAccountHeaderSummary";
    public static final String GET_DEFENDANT_ACCOUNT_HISTORY = "getDefendantAccountHistory";
    public static final String SEARCH_DEFENDANT_ACCOUNTS = "searchDefendantAccounts";
    public static final String GET_PAYMENT_TERMS = "LIBRA.get_payment_terms";
    public static final String ADD_PAYMENT_TERMS = "LIBRA.add_payment_terms";
    public static final String GET_DEFENDANT_AT_A_GLANCE = "getDefendantAccountAtAGlance";
    public static final String ADD_ENFORCEMENT = "LIBRA.addEnforcement";
    public static final String GET_CONSOLIDATED_ACCOUNTS = "getDefendantAccountConsolidated";

    public static final String GET_DEFENDANT_ACCOUNT_PARTY = "LIBRA.get_defendant_account_party";
    public static final String ADD_DEFENDANT_ACCOUNT_PARTY = "LIBRA.add_defendant_account_party";
    public static final String REPLACE_DEFENDANT_ACCOUNT_PARTY = "LIBRA.replace_defendant_account_party";
    public static final String PATCH_DEFENDANT_ACCOUNT = "updateDefendantAccount";
    public static final String GET_ENFORCEMENT_STATUS = "getDefendantAccountEnforcementStatus";

    public static final String ADD_PAYMENT_CARD_REQUEST = "LIBRA.of_add_defendant_account_pcr";
    private static final String ACCOUNT_NOT_FOUND_ERROR_CODE = "-20013";

    private static final String LEGACY_HISTORY_ACCOUNT_NOT_FOUND_ERROR_CODE = "-6502";

    private final GatewayService gatewayService;
    private final LegacyGatewayProperties legacyGatewayProperties;
    private final CourtService courtService;
    private final LegacyLocalJusticeAreaService legacyLocalJusticeAreaService;
    private final HistoryItemOrderingService historyItemOrderingService;
    private final LegacyBusinessUnitCodeResolver legacyBusinessUnitCodeResolver;

    private final ResultLegacyRepository resultRepository;

    private final FeatureToggleApi featureToggleApi;

    /* ---- Mappers ---- */
    private final DefendantAccountHistoryLegacyResponseMapper legacyDefendantAccountHistoryResponseMapper;
    private final LegacyConsolidatedAccountMapper legacyConsolidatedAccountMapper;
    private final UpdateDefendantAccountRequestMapper updateDefendantAccountRequestMapper;
    private final LegacyUpdateDefendantAccountResponseMapper legacyUpdateDefendantAccountResponseMapper;

    public DefendantAccountHeaderSummary getHeaderSummary(Long defendantAccountId) {
        log.debug(":getHeaderSummary: id: {}", defendantAccountId);

        try {
            return toHeaderSumaryDto(retrieveHeaderSummary(defendantAccountId));

        } catch (RuntimeException e) {
            log.error(":getHeaderSummary: problem with call to Legacy: {}", e.getClass().getName());
            log.error(":getHeaderSummary:", e);
            throw e;
        }
    }

    public BigDecimal getAccountBalanceForPaymentCardRequest(Long defendantAccountId) {
        LegacyGetDefendantAccountHeaderSummaryResponse response = retrieveHeaderSummary(defendantAccountId);
        String accountBalance = Optional.ofNullable(response)
            .map(LegacyGetDefendantAccountHeaderSummaryResponse::getPaymentStateSummary)
            .map(paymentStateSummary -> paymentStateSummary.getAccountBalance())
            .orElse(null);

        if (accountBalance == null || accountBalance.isBlank()) {
            throw createGatewayException(HttpStatus.BAD_GATEWAY,
                "Legacy account header summary has no account balance", null, null);
        }

        try {
            return new BigDecimal(accountBalance.trim());
        } catch (NumberFormatException exception) {
            IllegalArgumentException invalidBalance = new IllegalArgumentException(
                "Legacy account header summary has an invalid account balance", exception);
            throw createGatewayException(HttpStatus.BAD_GATEWAY,
                "Legacy account header summary has an invalid account balance", null, invalidBalance);
        }
    }

    private LegacyGetDefendantAccountHeaderSummaryResponse retrieveHeaderSummary(Long defendantAccountId) {
        Response<LegacyGetDefendantAccountHeaderSummaryResponse> response = gatewayService.postToGateway(
            GET_HEADER_SUMMARY, LegacyGetDefendantAccountHeaderSummaryResponse.class,
            createGetDefendantAccountRequest(defendantAccountId.toString()), null
        );

        if (response.hasErrorResponse() && ACCOUNT_NOT_FOUND_ERROR_CODE.equals(
            response.responseEntity.getErrorResponse().getErrorCode())) {
            throw new DefendantAccountNotFoundException(defendantAccountId);
        }

        checkResponseForError(response, "getHeaderSummary");
        // TODO: Add XSD validation of the XML response
        return response.responseEntity;
    }

    @Override
    public GetDefendantAccountConsolidatedAccountsResult getConsolidatedAccounts(Long defendantAccountId) {
        log.debug(":getConsolidatedAccounts: id: {}", defendantAccountId);

        try {
            Response<LegacyGetDefendantAccountConsolidatedAccountsResponse> response = gatewayService.postToGateway(
                GET_CONSOLIDATED_ACCOUNTS,
                LegacyGetDefendantAccountConsolidatedAccountsResponse.class,
                createGetDefendantAccountRequest(defendantAccountId.toString()),
                null
            );

            if (HttpStatus.OK.equals(response.code) && response.hasErrorResponse()
                && ACCOUNT_NOT_FOUND_ERROR_CODE.equals(
                response.responseEntity.getErrorResponse().getErrorCode())) {
                // Legacy also reports "account not found" for an existing account with no children.
                LegacyGetDefendantAccountHeaderSummaryResponse header = retrieveHeaderSummary(defendantAccountId);
                if (Boolean.FALSE.equals(header.getHasConsolidatedAccounts()) && header.getVersion() != null) {
                    return GetDefendantAccountConsolidatedAccountsResult.builder()
                        .payload(List.of())
                        .version(header.getVersion())
                        .build();
                }
            }

            checkResponseForError(response, "getConsolidatedAccounts");

            return legacyConsolidatedAccountMapper.toResponse(response.responseEntity);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                throw new DefendantAccountNotFoundException(defendantAccountId);
            }
            throw e;
        } catch (RuntimeException e) {
            log.error(":getConsolidatedAccounts: problem with call to Legacy: {}", e.getClass().getName());
            log.error(":getConsolidatedAccounts:", e);
            throw e;
        }
    }

    @Override
    public DefendantAccountHistoryResponse getHistory(Long defendantAccountId, DefendantAccountHistoryFilter filter) {
        Response<GetDefendantAccountHistoryLegacyResponse> response = gatewayService.postToGateway(
            GET_DEFENDANT_ACCOUNT_HISTORY,
            GetDefendantAccountHistoryLegacyResponse.class,
            createGetDefendantAccountHistoryRequest(defendantAccountId, filter),
            null
        );

        if (isLegacyHistoryAccountNotFound(response)) {
            throw new EntityNotFoundException("Defendant account history not found");
        }

        checkResponseForError(response, "getHistory");

        DefendantAccountHistoryResponse mappedResponse =
            legacyDefendantAccountHistoryResponseMapper.toOpal(response.responseEntity);

        mappedResponse.setHistoryItems(
            mappedResponse.getHistoryItems().stream()
                .sorted(historyItemOrderingService.newestFirstDefendantHistoryComparator())
                .toList()
        );

        return mappedResponse;
    }

    public DefendantAccountSearchResultsDto searchDefendantAccounts(AccountSearchDto accountSearchDto) {
        LegacyDefendantAccountSearchCriteria criteria =
            LegacyDefendantAccountSearchCriteria.fromAccountSearchDto(accountSearchDto);
        log.debug(
            ":searchDefendantAccounts: criteria: {} via gateway {}", criteria.toJson(),
            legacyGatewayProperties.getUrl()
        );
        Response<LegacyDefendantAccountsSearchResults> response = gatewayService.postToGateway(
            SEARCH_DEFENDANT_ACCOUNTS, LegacyDefendantAccountsSearchResults.class, criteria, null);

        return response.responseEntity.toDefendantAccountSearchResultsDto();

    }

    /* This is probably common code that will be needed across multiple Legacy requests to get
    Defendant Account details. */
    public static LegacyGetDefendantAccountRequest createGetDefendantAccountRequest(String defendantAccountId) {
        return LegacyGetDefendantAccountRequest.builder()
            .defendantAccountId(defendantAccountId)
            .build();
    }

    static GetDefendantAccountHistoryLegacyRequest createGetDefendantAccountHistoryRequest(
        Long defendantAccountId,
        DefendantAccountHistoryFilter filter
    ) {
        List<HistoryItemType> itemTypes =
            (filter == null || filter.getItemTypes() == null || filter.getItemTypes().isEmpty())
                ? List.of(HistoryItemType.values()) : filter.getItemTypes();

        return GetDefendantAccountHistoryLegacyRequest.builder()
            .defendantAccountId(String.valueOf(defendantAccountId))
            .fromDate(filter != null ? filter.getDateFrom() : null)
            .toDate(filter != null ? filter.getDateTo() : null)
            .itemTypes(itemTypes.stream()
                .map(LegacyDefendantAccountService::toLegacyHistoryItemType)
                .toList())
            .build();
    }

    private static String toLegacyHistoryItemType(HistoryItemType itemType) {
        return itemType.getResponseValue();
    }

    DefendantAccountHeaderSummary toHeaderSumaryDto(
        LegacyGetDefendantAccountHeaderSummaryResponse response) {

        var legacyParty = response.getPartyDetails();
        PartyDetailsCommon opalPartyDetails = null;

        if (legacyParty != null) {
            var legacyOrg = legacyParty.getOrganisationDetails();
            var legacyInd = legacyParty.getIndividualDetails();

            List<OrganisationAliasCommon> orgAliases = (legacyOrg != null && legacyOrg.getOrganisationAliases() != null)
                ? Arrays.stream(legacyOrg.getOrganisationAliases())
                .filter(a -> a.getAliasId() != null && a.getOrganisationName() != null)
                .map(a -> OrganisationAliasCommon.builder()
                    .aliasId(a.getAliasId())
                    .sequenceNumber(a.getSequenceNumber() != null ? a.getSequenceNumber().intValue() : null)
                    .organisationName(a.getOrganisationName())
                    .build())
                .collect(Collectors.toList())
                : Collections.emptyList();

            List<IndividualAliasCommon> indAliases = (legacyInd != null && legacyInd.getIndividualAliases() != null)
                ? Arrays.stream(legacyInd.getIndividualAliases())
                .filter(a -> a.getAliasId() != null)
                .map(a -> IndividualAliasCommon.builder()
                    .aliasId(a.getAliasId())
                    .sequenceNumber(a.getSequenceNumber() != null ? a.getSequenceNumber().intValue() : null)
                    .surname(a.getSurname())
                    .forenames(a.getForenames())
                    .build())
                .collect(Collectors.toList())
                : Collections.emptyList();

            OrganisationDetailsCommon opalOrg =
                Boolean.TRUE.equals(legacyParty.getOrganisationFlag()) && legacyOrg != null
                    ? OrganisationDetailsCommon.builder()
                    .organisationName(legacyOrg.getOrganisationName())
                    .organisationAliases(orgAliases)
                    .build()
                    : null;

            IndividualDetailsCommon opalInd =
                !Boolean.TRUE.equals(legacyParty.getOrganisationFlag()) && legacyInd != null
                    ? IndividualDetailsCommon.builder()
                    .title(legacyInd.getTitle())
                    .forenames(legacyInd.getForenames())
                    .surname(legacyInd.getSurname())
                    .dateOfBirth(legacyInd.getDateOfBirth() != null ? legacyInd.getDateOfBirth().toString() : null)
                    .age(legacyInd.getAge())
                    .nationalInsuranceNumber(legacyInd.getNationalInsuranceNumber())
                    .individualAliases(indAliases)
                    .build()
                    : null;

            opalPartyDetails = PartyDetailsCommon.builder()
                .partyId(legacyParty.getPartyId())
                .organisationFlag(legacyParty.getOrganisationFlag())
                .organisationDetails(opalOrg)
                .individualDetails(opalInd)
                .build();
        }

        BusinessUnitSummaryCommon bu = response.getBusinessUnitSummary() == null ? null
            : BusinessUnitSummaryCommon.builder()
              .businessUnitId(Short.valueOf(response.getBusinessUnitSummary().getBusinessUnitId()))
              .businessUnitName(response.getBusinessUnitSummary().getBusinessUnitName())
              .businessUnitCode(legacyBusinessUnitCodeResolver.resolve(
                  response.getBusinessUnitSummary().getBusinessUnitId(),
                  response.getBusinessUnitSummary().getBusinessUnitCode()
              ))
              .welshSpeaking(toWelshSpeaking(response.getBusinessUnitSummary().getWelshSpeaking()))
              .build();

        AccountStatusReferenceCommon status = response.getAccountStatusReference() == null ? null
            : AccountStatusReferenceCommon.builder()
                .accountStatusCode(
                    AccountStatusCodeEnum.fromValue(response.getAccountStatusReference().getAccountStatusCode()))
                .accountStatusDisplayName(
                    Optional.ofNullable(response.getAccountStatusReference().getAccountStatusDisplayName())
                        .orElse(SpecificationUtils.mapAccountStatusDisplayName(
                            response.getAccountStatusReference().getAccountStatusCode()))
                )
                .build();

        // ----- Payment State Summary (never null numbers) -----
        PaymentStateSummaryCommon pay = response.getPaymentStateSummary() == null ? null
            : PaymentStateSummaryCommon.builder()
                .imposedAmount(toBigDecimalOrZero(response.getPaymentStateSummary().getImposedAmount()))
                .arrearsAmount(toBigDecimalOrZero(response.getPaymentStateSummary().getArrearsAmount()))
                .paidAmount(toBigDecimalOrZero(response.getPaymentStateSummary().getPaidAmount()))
                .accountBalance(toBigDecimalOrZero(response.getPaymentStateSummary().getAccountBalance()))
                .build();

        GetDefendantAccountHeaderSummary200Response defendantAccHeaderSummaryResponse =
            GetDefendantAccountHeaderSummary200Response.builder()
                .defendantAccountId(response.getDefendantAccountId())
                .defendantAccountPartyId(response.getDefendantPartyId())
                .accountNumber(response.getAccountNumber())
                .parentGuardianPartyId(response.getParentGuardianPartyId())
                .debtorType(response.getDebtorType() == null ? DebtorTypeEnum.DEFENDANT
                    : DebtorTypeEnum.fromValue(response.getDebtorType()))
                .isYouth(Optional.ofNullable(response.getIsYouth()).orElse(Boolean.FALSE))
                .accountStatusReference(status)
                .accountType(
                    response.getAccountType() == null ? null : AccountTypeEnum.fromValue(response.getAccountType()))
                .prosecutorCaseReference(response.getProsecutorCaseReference())
                .fixedPenaltyTicketNumber(response.getFixedPenaltyTicketNumber())
                .businessUnitSummary(bu)
                .paymentStateSummary(pay)
                .partyDetails(opalPartyDetails)
                .hasConsolidatedAccounts(
                    Optional.ofNullable(response.getHasConsolidatedAccounts()).orElse(Boolean.FALSE))
                .originatorType(
                    response.getOriginatorType() == null ? null :
                        OriginatorTypeEnum.fromValue(response.getOriginatorType()))
                .originatorName(response.getOriginatorName())
                .collectionOrder(response.getCollectionOrder())
                .build();

        return DefendantAccountHeaderSummary.builder()
            .version(Optional.ofNullable(response.getVersion()).orElse(BigInteger.ONE))
            .response(defendantAccHeaderSummaryResponse)
            .build();
    }


    static BigDecimal toBigDecimalOrZero(Object input) {
        if (input == null) {
            return BigDecimal.ZERO;
        }
        if (input instanceof BigDecimal) {
            return (BigDecimal) input;
        }
        if (input instanceof CharSequence) {
            String s = input.toString().trim();
            if (s.isEmpty()) {
                return BigDecimal.ZERO;
            }
            try {
                return new BigDecimal(s);
            } catch (NumberFormatException e) {
                log.warn(":toBigDecimalOrZero: Invalid number format for input '{}'. Defaulting to ZERO.", s, e);
                return BigDecimal.ZERO;
            }
        }
        if (input instanceof Number) {
            return BigDecimal.valueOf(((Number) input).doubleValue());
        }
        log.warn(":toBigDecimalOrZero: Unsupported type {}. Defaulting to ZERO.", input.getClass().getName());
        return BigDecimal.ZERO;
    }

    private GetDefendantAccountPaymentTermsResponse toPaymentTermsResponse(
        LegacyGetDefendantAccountPaymentTermsResponse legacy) {

        if (legacy == null) {
            return null;
        }

        return GetDefendantAccountPaymentTermsResponse.builder()
            .version(Optional.ofNullable(legacy.getVersion())
                .map(v -> BigInteger.valueOf(v.longValue()))
                .orElse(BigInteger.ONE))
            .paymentTerms(toPaymentTerms(legacy.getPaymentTerms()))
            .paymentCardLastRequested(legacy.getPaymentCardLastRequested())
            .lastEnforcement(legacy.getLastEnforcement())
            .build();
    }

    private static PaymentTerms toPaymentTerms(LegacyPaymentTerms legacy) {
        if (legacy == null) {
            return null;
        }
        return PaymentTerms.builder()
            .daysInDefault(legacy.getDaysInDefault())
            .dateDaysInDefaultImposed(legacy.getDateDaysInDefaultImposed())
            .extension(legacy.isExtension())
            .reasonForExtension(legacy.getReasonForExtension())
            .paymentTermsType(toPaymentTermsType(legacy.getPaymentTermsType()))
            .effectiveDate(legacy.getEffectiveDate())
            .instalmentPeriod(toInstalmentPeriod(legacy.getInstalmentPeriod()))
            .lumpSumAmount(legacy.getLumpSumAmount())
            .instalmentAmount(legacy.getInstalmentAmount())
            .postedDetails(toPostedDetails(legacy.getPostedDetails()))
            .build();
    }

    static PaymentTermsType toPaymentTermsType(LegacyPaymentTermsType legacy) {
        if (legacy == null) {
            return null;
        }

        PaymentTermsType.PaymentTermsTypeCode code = null;
        if (legacy.getPaymentTermsTypeCode() != null) {
            code = PaymentTermsType.PaymentTermsTypeCode.fromValue(
                legacy.getPaymentTermsTypeCode().name()
            );
        }

        return PaymentTermsType.builder()
            .paymentTermsTypeCode(code)
            .build();
    }

    static InstalmentPeriod toInstalmentPeriod(LegacyInstalmentPeriod legacy) {
        if (legacy == null) {
            return null;
        }

        InstalmentPeriod.InstalmentPeriodCode code = null;
        if (legacy.getInstalmentPeriodCode() != null) {
            code = InstalmentPeriod.InstalmentPeriodCode.fromValue(
                legacy.getInstalmentPeriodCode().name()
            );
        }

        return InstalmentPeriod.builder()
            .instalmentPeriodCode(code)
            .build();
    }

    private static PostedDetails toPostedDetails(LegacyPostedDetails legacy) {
        if (legacy == null) {
            return null;
        }

        return PostedDetails.builder()
            .postedDate(legacy.getPostedDate())
            .postedBy(legacy.getPostedBy())
            .postedByName(legacy.getPostedByName())
            .build();
    }

    private static <T, R> R mapSafe(T obj, Function<T, R> f) {
        return obj == null ? null : f.apply(obj);
    }

    @Override
    public GetDefendantAccountAtAGlanceResponse getAtAGlance(Long defendantAccountId) {
        log.info(":getAtAGlance: id: {}", defendantAccountId);

        Response<LegacyGetDefendantAccountAtAGlanceResponse> response = gatewayService.postToGateway(
            GET_DEFENDANT_AT_A_GLANCE, LegacyGetDefendantAccountAtAGlanceResponse.class,
            createGetDefendantAccountRequest(defendantAccountId.toString()), null
        );

        checkResponseForError(response, "getAtAGlance");

        return toDefendantAtAGlanceResponse(response.responseEntity);

    }

    private GetDefendantAccountAtAGlanceResponse toDefendantAtAGlanceResponse(
        LegacyGetDefendantAccountAtAGlanceResponse src) {
        if (src == null) {
            return null;
        }

        return GetDefendantAccountAtAGlanceResponse.builder()
            .payload(AtAGlanceResponseDefendantAccount.builder()
                .defendantAccountId(src.getDefendantAccountId())
                .accountNumber(src.getAccountNumber())
                .debtorType(toDebtorType(src.getDebtorType()))
                .isYouth(src.isYouth())
                .partyDetails(toPartyDetails(src.getPartyDetails()))
                .address(toAddress(src.getAddress()))
                .languagePreferences(src.getLanguagePreferences() == null
                    ? JsonNullable.undefined()
                    : JsonNullable.of(toLanguagePreferences(src.getLanguagePreferences())))
                .paymentTerms(toPaymentTermsFromSummary(src.getPaymentTermsSummary()))
                .enforcementStatus(toEnforcementStatus(src.getEnforcementStatusSummary()))
                .commentsAndNotes(src.getCommentsAndNotes() == null
                    ? JsonNullable.undefined()
                    : JsonNullable.of(toComments(src.getCommentsAndNotes())))
                .build())
            .version(src.getVersion())
            .build();
    }

    private AtAGlanceResponseDefendantAccount.DebtorTypeEnum toDebtorType(String debtorType) {
        if (debtorType == null) {
            return null;
        }

        return switch (debtorType) {
            case "PERSON", "Defendant" -> AtAGlanceResponseDefendantAccount.DebtorTypeEnum.DEFENDANT;
            case "PARENT/GUARDIAN", "Parent/Guardian" ->
                AtAGlanceResponseDefendantAccount.DebtorTypeEnum.PARENT_GUARDIAN;
            default -> AtAGlanceResponseDefendantAccount.DebtorTypeEnum.fromValue(debtorType);
        };
    }

    private PartyDetailsCommonStrict toPartyDetails(
        LegacyPartyDetails src) {
        if (src == null) {
            return null;
        }
        validateAtAGlancePartyDetails(src);

        return PartyDetailsCommonStrict.builder()
            .partyId(src.getPartyId())
            .organisationFlag(src.getOrganisationFlag())
            .organisationDetails(src.getOrganisationDetails() == null
                ? JsonNullable.undefined()
                : JsonNullable.of(toOrganisationDetails(src.getOrganisationDetails())))
            .individualDetails(src.getIndividualDetails() == null
                ? JsonNullable.undefined()
                : JsonNullable.of(toIndividualDetails(src.getIndividualDetails())))
            .build();
    }

    private void validateAtAGlancePartyDetails(LegacyPartyDetails src) {
        boolean isOrganisation = Boolean.TRUE.equals(src.getOrganisationFlag());
        boolean hasOrganisationDetails = src.getOrganisationDetails() != null;
        boolean hasIndividualDetails = src.getIndividualDetails() != null;

        if (isOrganisation && !hasOrganisationDetails) {
            throw new IllegalStateException(
                "At-a-glance party details are invalid: organisation_details is required when organisation_flag=true");
        }

        if (!isOrganisation && !hasIndividualDetails) {
            throw new IllegalStateException(
                "At-a-glance party details are invalid: individual_details is required when organisation_flag=false");
        }

        if (isOrganisation && hasIndividualDetails) {
            throw new IllegalStateException(
                "At-a-glance party details are invalid: individual_details must be null when organisation_flag=true");
        }

        if (!isOrganisation && hasOrganisationDetails) {
            throw new IllegalStateException(
                "At-a-glance party details are invalid: organisation_details must be null when "
                    + "organisation_flag=false");
        }
    }

    private OrganisationDetailsCommonStrict toOrganisationDetails(
        uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails src) {
        if (src == null) {
            return null;
        }
        List<OrganisationAliasCommon> aliases = Optional
            .ofNullable(src.getOrganisationAliases())
            .map(Arrays::asList)
            .orElseGet(List::of)
            .stream()
            .map(this::toOrganisationAlias)
            .filter(Objects::nonNull)
            .toList();

        return OrganisationDetailsCommonStrict.builder()
            .organisationName(src.getOrganisationName())
            .organisationAliases(aliases.isEmpty() ? JsonNullable.undefined() : JsonNullable.of(aliases))
            .build();
    }

    private OrganisationAliasCommon toOrganisationAlias(
        uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails.OrganisationAlias el) {
        if (el == null) {
            return null;
        }
        return OrganisationAliasCommon.builder()
            .aliasId(el.getAliasId())
            .sequenceNumber(el.getSequenceNumber() == null ? null : el.getSequenceNumber().intValue())
            .organisationName(el.getOrganisationName())
            .build();
    }

    private IndividualDetailsCommonStrict toIndividualDetails(
        uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails src) {
        if (src == null) {
            return null;
        }

        List<IndividualAliasCommonStrict> aliases = Optional
            .ofNullable(src.getIndividualAliases())
            .map(Arrays::asList)
            .orElseGet(List::of)
            .stream()
            .map(this::toIndividualAlias)
            .filter(Objects::nonNull)
            .toList();

        return IndividualDetailsCommonStrict.builder()
            .title(JsonNullable.of(src.getTitle()))
            .forenames(JsonNullable.of(src.getForenames()))
            .surname(src.getSurname())
            .dateOfBirth(JsonNullable.of(src.getDateOfBirth() == null ? null : src.getDateOfBirth().toString()))
            .age(JsonNullable.of(src.getAge()))
            .nationalInsuranceNumber(JsonNullable.of(src.getNationalInsuranceNumber()))
            .individualAliases(JsonNullable.of(aliases))
            .build();
    }

    private IndividualAliasCommonStrict toIndividualAlias(
        uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails.IndividualAlias el) {
        if (el == null) {
            return null;
        }
        return IndividualAliasCommonStrict.builder()
            .aliasId(el.getAliasId())
            .sequenceNumber(el.getSequenceNumber() == null ? null : el.getSequenceNumber().intValue())
            .surname(el.getSurname())
            .forenames(JsonNullable.of(el.getForenames()))
            .build();
    }

    private AddressDetailsCommonStrict toAddress(
        AddressDetailsLegacy src) {
        if (src == null) {
            return null;
        }
        return AddressDetailsCommonStrict.builder()
            .addressLine1(src.getAddressLine1())
            .addressLine2(JsonNullable.of(src.getAddressLine2()))
            .addressLine3(JsonNullable.of(src.getAddressLine3()))
            .addressLine4(JsonNullable.of(src.getAddressLine4()))
            .addressLine5(JsonNullable.of(src.getAddressLine5()))
            .postcode(JsonNullable.of(src.getPostcode()))
            .build();
    }

    private LanguagePreferencesCommonStrict toLanguagePreferences(
        uk.gov.hmcts.opal.dto.legacy.common.LanguagePreferences src) {
        if (src == null) {
            return null;
        }

        String docCode = Optional.ofNullable(src.getDocumentLanguagePreference())
            .map(uk.gov.hmcts.opal.dto.legacy.common.LanguagePreferences.DocumentLanguagePreference
                ::getDocumentLanguageCode)
            .orElse(null);

        String hearingCode = Optional.ofNullable(src.getHearingLanguagePreference())
            .map(uk.gov.hmcts.opal.dto.legacy.common.LanguagePreferences.HearingLanguagePreference
                ::getHearingLanguageCode)
            .orElse(null);

        return LanguagePreferencesCommonStrict.builder()
            .documentLanguagePreference(toLanguagePreference(docCode))
            .hearingLanguagePreference(toLanguagePreference(hearingCode))
            .build();
    }

    private LanguagePreferenceCommonStrict toLanguagePreference(String code) {
        if (code == null) {
            return null;
        }

        return LanguagePreferenceCommonStrict.builder()
            .languageCode(LanguagePreferenceCommonStrict.LanguageCodeEnum.fromValue(code))
            .languageDisplayName(LanguagePreferenceCommonStrict.LanguageDisplayNameEnum.fromValue(
                "CY".equals(code) ? "Welsh and English" : "English only"))
            .build();
    }

    private PaymentTermsSummaryCommonStrict toPaymentTermsFromSummary(
        uk.gov.hmcts.opal.dto.legacy.common.PaymentTermsSummary src) {
        if (src == null) {
            return null;
        }

        String typeCode = Optional.ofNullable(src.getPaymentTermsType())
            .map(LegacyPaymentTermsType::getPaymentTermsTypeCode)
            .map(Enum::name)
            .orElse(null);

        String instalmentCode = Optional.ofNullable(src.getInstalmentPeriod())
            .map(LegacyInstalmentPeriod::getInstalmentPeriodCode)
            .map(Enum::name)
            .orElse(null);

        return PaymentTermsSummaryCommonStrict.builder()
            .paymentTermsType(toGeneratedPaymentTermsType(typeCode))
            .effectiveDate(JsonNullable.of(src.getEffectiveDate()))
            .instalmentPeriod(instalmentCode == null
                ? JsonNullable.undefined()
                : JsonNullable.of(toGeneratedInstalmentPeriod(instalmentCode)))
            .lumpSumAmount(JsonNullable.of(src.getLumpSumAmount()))
            .instalmentAmount(JsonNullable.of(src.getInstalmentAmount()))
            .build();
    }

    private PaymentTermsTypeCommonStrict toGeneratedPaymentTermsType(String code) {
        if (code == null) {
            return null;
        }

        return PaymentTermsTypeCommonStrict.builder()
            .paymentTermsTypeCode(PaymentTermsTypeCommonStrict.PaymentTermsTypeCodeEnum.fromValue(code))
            .paymentTermsTypeDisplayName(
                PaymentTermsTypeCommonStrict.PaymentTermsTypeDisplayNameEnum.fromValue(
                    switch (code) {
                        case "B" -> "By date";
                        case "P" -> "Paid";
                        case "I" -> "Instalments";
                        default -> throw new IllegalArgumentException("Invalid payment terms type code: " + code);
                    }))
            .build();
    }

    private InstalmentPeriodCommonStrict toGeneratedInstalmentPeriod(String code) {
        if (code == null) {
            return null;
        }

        return InstalmentPeriodCommonStrict.builder()
            .instalmentPeriodCode(InstalmentPeriodCommonStrict.InstalmentPeriodCodeEnum.fromValue(code))
            .instalmentPeriodDisplayName(
                InstalmentPeriodCommonStrict.InstalmentPeriodDisplayNameEnum.fromValue(
                    switch (code) {
                        case "W" -> "Weekly";
                        case "M" -> "Monthly";
                        case "F" -> "Fortnightly";
                        default -> throw new IllegalArgumentException("Invalid instalment period code: " + code);
                    }))
            .build();
    }

    private EnforcementStatusSummaryCommonStrict toEnforcementStatus(
        uk.gov.hmcts.opal.dto.legacy.common.EnforcementStatusSummary src) {
        if (src == null) {
            return null;
        }

        return EnforcementStatusSummaryCommonStrict.builder()
            .lastEnforcementAction(src.getLastEnforcementAction() == null
                ? JsonNullable.undefined()
                : JsonNullable.of(toLastEnforcementAction(src.getLastEnforcementAction())))
            .collectionOrderMade(src.getCollectionOrderMade())
            .defaultDaysInJail(JsonNullable.of(src.getDefaultDaysInJail()))
            .enforcementOverride(src.getEnforcementOverride() == null
                ? JsonNullable.undefined()
                : JsonNullable.of(toEnforcementOverride(src.getEnforcementOverride())))
            .lastMovementDate(JsonNullable.of(src.getLastMovementDate()))
            .build();
    }

    private LastEnforcementActionCommonStrict toLastEnforcementAction(
        uk.gov.hmcts.opal.dto.common.LastEnforcementAction src) {
        if (src == null) {
            return null;
        }

        return LastEnforcementActionCommonStrict.builder()
            .lastEnforcementActionId(src.getLastEnforcementActionId())
            .lastEnforcementActionTitle(JsonNullable.of(src.getLastEnforcementActionTitle()))
            .build();
    }

    private EnforcementOverrideCommonStrict toEnforcementOverride(
        uk.gov.hmcts.opal.dto.common.EnforcementOverride src) {
        if (src == null) {
            return null;
        }

        return EnforcementOverrideCommonStrict.builder()
            .enforcementOverrideResult(src.getEnforcementOverrideResult() == null
                ? JsonNullable.undefined()
                : JsonNullable.of(EnforcementOverrideResultReferenceCommonStrict.builder()
                    .enforcementOverrideResultId(src.getEnforcementOverrideResult().getEnforcementOverrideId())
                    .enforcementOverrideResultTitle(src.getEnforcementOverrideResult().getEnforcementOverrideTitle())
                    .build()))
            .enforcer(src.getEnforcer() == null ? JsonNullable.undefined()
                : JsonNullable.of(EnforcerReferenceCommonStrict.builder()
                    .enforcerId(src.getEnforcer().getEnforcerId())
                    .enforcerName(src.getEnforcer().getEnforcerName())
                    .build()))
            .lja(src.getLja() == null ? JsonNullable.undefined()
                : JsonNullable.of(LjaReferenceCommonStrict.builder()
                    .ljaId(src.getLja().getLjaId() == null ? null : src.getLja().getLjaId().longValue())
                    .ljaCode(JsonNullable.of(src.getLja().getLjaCode()))
                    .ljaName(src.getLja().getLjaName())
                    .build()))
            .build();
    }

    private CommentsAndNotesCommonStrict toComments(
        uk.gov.hmcts.opal.dto.legacy.common.CommentsAndNotes src) {
        if (src == null) {
            return null;
        }

        return CommentsAndNotesCommonStrict.builder()
            .accountComment(JsonNullable.of(src.getAccountComment()))
            .freeTextNote1(JsonNullable.of(src.getFreeTextNote1()))
            .freeTextNote2(JsonNullable.of(src.getFreeTextNote2()))
            .freeTextNote3(JsonNullable.of(src.getFreeTextNote3()))
            .build();
    }

    @Override
    public UpdateDefendantAccountResponse updateDefendantAccount(Long defendantAccountId, String businessUnitId,
        @NonNull UpdateDefendantAccountRequest request, String postedBy, String postedByName) {

        log.info("Legacy :updateDefendantAccount: id: {}", defendantAccountId);

        // build legacy request object with mapped fields from UpdateDefendantAccountRequest
        // pass 'version' into the mapper/to-legacy request builder
        LegacyUpdateDefendantAccountRequest legacyRequest =
            updateDefendantAccountRequestMapper.toLegacyUpdateDefendantAccountRequest(request);

        // Send the request to the gateway service
        Response<LegacyUpdateDefendantAccountResponse> gwResponse = gatewayService.postToGateway(
            PATCH_DEFENDANT_ACCOUNT, LegacyUpdateDefendantAccountResponse.class,
            legacyRequest, null
        );

        checkResponseForError(gwResponse, "updateDefendantAccount");

        return legacyUpdateDefendantAccountResponseMapper.toUpdateDefendantAccountResponse(gwResponse.responseEntity);
    }

    private List<ResultResponsesLegacy> mapResultResponses(List<ResultResponse> responses) {
        if (responses == null || responses.isEmpty()) {
            return Collections.emptyList();
        }
        return responses.stream()
            .filter(Objects::nonNull)
            .map(r -> ResultResponsesLegacy.builder()
                .parameterName(r.getParameterName())
                .response(r.getResponse())
                .build())
            .collect(Collectors.toList());
    }

    private LegacyPaymentTerms mapPaymentTerms(PaymentTerms pt) {
        if (pt == null) {
            return null;
        }

        return LegacyPaymentTerms.builder()
            .daysInDefault(pt.getDaysInDefault())
            .dateDaysInDefaultImposed(pt.getDateDaysInDefaultImposed())
            .extension(pt.isExtension())
            .reasonForExtension(pt.getReasonForExtension())
            .paymentTermsType(mapLegacyPaymentTermsType(pt.getPaymentTermsType()))
            .effectiveDate(pt.getEffectiveDate())
            .instalmentPeriod(mapLegacyInstalmentPeriod(pt.getInstalmentPeriod()))
            .lumpSumAmount(pt.getLumpSumAmount())
            .instalmentAmount(pt.getInstalmentAmount())
            .postedDetails(mapLegacyPostedDetails(pt.getPostedDetails()))
            .build();
    }

    LegacyPostedDetails mapLegacyPostedDetails(PostedDetails pd) {
        if (pd == null) {
            return null;
        }
        LegacyPostedDetails lpd = new LegacyPostedDetails();
        lpd.setPostedDate(pd.getPostedDate());
        lpd.setPostedBy(pd.getPostedBy());
        lpd.setPostedByName(pd.getPostedByName());
        return lpd;
    }

    LegacyPaymentTermsType mapLegacyPaymentTermsType(PaymentTermsType modern) {
        if (modern == null || modern.getPaymentTermsTypeCode() == null) {
            return null;
        }
        String code = modern.getPaymentTermsTypeCode().name();
        LegacyPaymentTermsType lpt = new LegacyPaymentTermsType();
        lpt.setPaymentTermsTypeCode(mapPaymentTermsTypeCodeEnum(code));
        return lpt;
    }

    LegacyInstalmentPeriod mapLegacyInstalmentPeriod(InstalmentPeriod modern) {
        if (modern == null || modern.getInstalmentPeriodCode() == null) {
            return null;
        }
        String code = modern.getInstalmentPeriodCode().name();
        LegacyInstalmentPeriod lip = new LegacyInstalmentPeriod();
        lip.setInstalmentPeriodCode(mapInstalmentPeriodCodeEnum(code));
        return lip;
    }

    LegacyPaymentTermsType.PaymentTermsTypeCode mapPaymentTermsTypeCodeEnum(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.toUpperCase()) {
            case "B" -> LegacyPaymentTermsType.PaymentTermsTypeCode.B;
            case "P" -> LegacyPaymentTermsType.PaymentTermsTypeCode.P;
            case "I" -> LegacyPaymentTermsType.PaymentTermsTypeCode.I;
            default -> throw new IllegalArgumentException("Unknown PaymentTermsType code: " + code);
        };
    }

    LegacyInstalmentPeriod.InstalmentPeriodCode mapInstalmentPeriodCodeEnum(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.toUpperCase()) {
            case "W" -> LegacyInstalmentPeriod.InstalmentPeriodCode.W;
            case "M" -> LegacyInstalmentPeriod.InstalmentPeriodCode.M;
            case "F" -> LegacyInstalmentPeriod.InstalmentPeriodCode.F;
            default -> throw new IllegalArgumentException("Unknown InstalmentPeriod code: " + code);
        };
    }


    @Override
    //TODO: Remove method, duplicated in refactored class
    public EnforcementStatus getEnforcementStatus(Long defendantAccountId) {
        log.debug(":getEnforcementStatus: id: {}", defendantAccountId);

        try {

            Response<LegacyGetDefendantAccountEnforcementStatusResponse> response = gatewayService.postToGateway(
                GET_ENFORCEMENT_STATUS, LegacyGetDefendantAccountEnforcementStatusResponse.class,
                createGetDefendantAccountRequest(defendantAccountId.toString()), null);

            checkResponseForError(response, "getEnforcementStatus");

            LegacyGetDefendantAccountEnforcementStatusResponse enforcementStatus = response.responseEntity;
            populateCourtCode(enforcementStatus);
            populateLjaCode(enforcementStatus);
            String nextPermittedActions = isNextPermittedActionsEnabled()
                ? retrieveEnforcementNextPermittedActions(enforcementStatus) : null;

            return toEnforcementStatusResponse(enforcementStatus, nextPermittedActions);

        } catch (RuntimeException e) {
            log.error(":getEnforcementStatus: problem with call to Legacy: {}", e.getClass().getName());
            log.error(":getEnforcementStatus:", e);
            throw e;
        }
    }

    private void populateCourtCode(LegacyGetDefendantAccountEnforcementStatusResponse enforcementStatus) {
        Optional.ofNullable(enforcementStatus)
            .map(es -> es.getEnforcementOverview())
            .map(eo -> eo.getEnforcementCourt()).ifPresent(this::populateCourtCode);
    }

    private void populateCourtCode(CourtReference courtRef) {
        courtRef.setCourtCode(courtService.getCourtById(courtRef.getCourtId()).getCourtCode());
    }

    private void populateLjaCode(LegacyGetDefendantAccountEnforcementStatusResponse enforcementStatus) {
        Optional.ofNullable(enforcementStatus)
            .map(es -> es.getEnforcementOverride())
            .map(eo -> eo.getLja()).ifPresent(this::populateLjaCode);
    }

    private void populateLjaCode(LegacyLjaReference ljaRef) {
        ljaRef.setLjaCode(legacyLocalJusticeAreaService.getLocalJusticeAreaEntityById(ljaRef.getLjaId())
            .getLjaCode());
    }

    private String toWelshSpeaking(String welshSpeaking) {
        return "true".equalsIgnoreCase(welshSpeaking) || "Y".equalsIgnoreCase(welshSpeaking) ? "Y" : "N";
    }

    private boolean isNextPermittedActionsEnabled() {
        boolean enabled = featureToggleApi.isFeatureEnabledWithPropertyValueDefault(FeatureFlags.RELEASE_1B_1_1,
            FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY, false);
        if (!enabled) {
            log.debug(":isNextPermittedActionsEnabled: next_permitted_actions is set to null because {} is disabled",
                FeatureFlags.RELEASE_1B_1_1);
        }
        return enabled;
    }

    private String retrieveEnforcementNextPermittedActions(LegacyGetDefendantAccountEnforcementStatusResponse status) {
        return getEnforcementActionResultId(status)
            .flatMap(resultRepository::findById)
            .map(ResultLegacyEntity::getEnfNextPermittedActions)
            .orElse(null);
    }

    private Optional<String> getEnforcementActionResultId(LegacyGetDefendantAccountEnforcementStatusResponse status) {
        return Optional.ofNullable(status)
            .map(LegacyGetDefendantAccountEnforcementStatusResponse::getLastEnforcementAction)
            .map(EnforcementAction::getResultReference)
            .map(ResultReference::getResultId);
    }

    private static <T> void checkResponseForError(Response<T> response, String method) {
        if (response.isError()) {
            log.error(":{}: legacy error HTTP {}", method, response.code);
            if (response.isException()) {
                log.error(":{}: exception:", method, response.exception);
                throw createGatewayException(response.code, "Legacy gateway exception", response.body,
                    response.exception);
            } else if (response.isLegacyFailure()) {
                log.error(":{}: legacy failure body:\n{}", method, response.body);
                throw createGatewayException(response.code, "Legacy gateway returned failure", response.body, null);
            }
            throw createGatewayException(response.code, "Legacy gateway error", response.body, null);
        } else if (response.isSuccessful()) {
            log.info(":{}: legacy success.", method);
        }
    }

    private static boolean isLegacyHistoryAccountNotFound(
        Response<GetDefendantAccountHistoryLegacyResponse> response
    ) {
        return response.hasErrorResponse()
            && LEGACY_HISTORY_ACCOUNT_NOT_FOUND_ERROR_CODE.equals(
                response.responseEntity.getErrorResponse().getErrorCode());
    }

    private static RuntimeException createGatewayException(HttpStatusCode status, String fallbackStatusText,
        String responseBody, Throwable exception) {
        HttpStatusCode statusCode =
            status == null || status == HttpStatus.OK ? HttpStatus.INTERNAL_SERVER_ERROR : status;

        String statusText =
            exception != null && exception.getMessage() != null ? exception.getMessage() : fallbackStatusText;

        byte[] body = responseBody == null ? null : responseBody.getBytes(StandardCharsets.UTF_8);

        return HttpServerErrorException.create(statusCode, statusText, HttpHeaders.EMPTY, body, StandardCharsets.UTF_8);
    }
}
