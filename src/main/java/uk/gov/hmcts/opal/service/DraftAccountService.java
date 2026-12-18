package uk.gov.hmcts.opal.service;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.VersionUtils.extractBigInteger;
import static uk.gov.hmcts.opal.util.VersionUtils.verifyUpdated;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.common.exceptions.standard.BadRequestException;
import uk.gov.hmcts.opal.SchemaPaths;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.logging.SecurityEventLoggingService;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.DraftAccountResponseDto;
import uk.gov.hmcts.opal.dto.DraftAccountSummaryDto;
import uk.gov.hmcts.opal.dto.DraftAccountsResponseDto;
import uk.gov.hmcts.opal.dto.ReplaceDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.UpdateDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.search.DraftAccountSearchDto;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.mapper.DraftAccountMapper;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.service.opal.DraftAccountPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.DraftAccountPdplLoggingService.Action;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.gov.hmcts.opal.service.opal.jpa.DraftAccountTransactional;
import uk.gov.hmcts.opal.service.proxy.DraftAccountPublishProxy;
import uk.gov.hmcts.opal.service.reference.validation.DraftAccountReferenceValidationServiceLocator;
import uk.gov.hmcts.opal.util.MapUtils;


@Service
@Slf4j(topic = "opal.DraftAccountService")
@RequiredArgsConstructor
@Qualifier("draftAccountService")
public class DraftAccountService {


    public static final String ADD_DRAFT_ACCOUNT_REQUEST_JSON =  SchemaPaths.ADD_DRAFT_ACCOUNT_REQUEST;
    public static final String REPLACE_DRAFT_ACCOUNT_REQUEST_JSON =  SchemaPaths.REPLACE_DRAFT_ACCOUNT_REQUEST;
    public static final String UPDATE_DRAFT_ACCOUNT_REQUEST_JSON =  SchemaPaths.UPDATE_DRAFT_ACCOUNT_REQUEST;
    public static final String ACCOUNT_DELETED_MESSAGE_FORMAT = """
        { "message": "Draft Account '%s' deleted"}""";
    public static final String EVENT_ACCOUNT_APPROVAL = "Business Function - Approval of Draft Account";

    private final DraftAccountTransactional draftAccountTransactional;

    private final UserStateService userStateService;

    private final JsonSchemaValidationService jsonSchemaValidationService;

    private final DraftAccountReferenceValidationServiceLocator refValidationServiceLocator;

    private final DraftAccountMapper draftAccountMapper;

    private final DraftAccountPublishProxy accountPublishProxy;

    private final DraftAccountPdplLoggingService loggingService;
    private final SecurityEventLoggingService securityEventLoggingService;
    private final Clock clock;
    private final FeatureToggleApi featureToggleApi;

    private final DraftAccountRepository draftAccountRepository;
    private final TransactionTemplate transactionTemplate;

    public DraftAccountResponseDto getDraftAccount(long draftAccountId) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.anyBusinessUnitUserHasAnyPermission(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS)) {
            DraftAccountEntity response = draftAccountTransactional.getDraftAccount(draftAccountId);
            Short buId = response.getBusinessUnit().getBusinessUnitId();

            loggingService.pdplForDraftAccount(response, Action.GET, userState, shouldFailOnPdplError());

            if (userState.hasBusinessUnitUserWithAnyPermission(buId, FinesPermission.DRAFT_ACCOUNT_PERMISSIONS)) {
                return toGetResponseDto(response);

            } else {
                throw new PermissionNotAllowedException(buId, FinesPermission.DRAFT_ACCOUNT_PERMISSIONS);

            }
        } else {
            throw new PermissionNotAllowedException(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS);

        }
    }

    public DraftAccountsResponseDto getDraftAccounts(
        Optional<List<Short>> optionalBusinessUnitIds, Optional<List<DraftAccountStatus>> optionalStatus,
        Optional<List<String>> optionalSubmittedBys, Optional<List<String>> optionalNotSubmittedBys,
        Optional<LocalDate> accountStatusDateFrom, Optional<LocalDate> accountStatusDateTo,
        Optional<DraftAccountSource> source) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();
        if (userState.anyBusinessUnitUserHasAnyPermission(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS)) {

            if (!featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
                source = source.or(() -> Optional.of(DraftAccountSource.MAC));
            }

            List<String> submittedBys = optionalSubmittedBys.orElse(Collections.emptyList());
            List<String> notSubmitted = optionalNotSubmittedBys.orElse(Collections.emptyList());
            log.debug(":getDraftAccounts: submitted by: {}; not submitted: {}", submittedBys, notSubmitted);
            if (!submittedBys.isEmpty() && !notSubmitted.isEmpty()) {
                // Request cannot include both submitted_by and not_submitted_by parameters
                throw new IllegalArgumentException(
                    "Cannot include both 'submitted_by' and 'not_submitted_by' parameters.");
            }

            List<DraftAccountStatus> statuses = optionalStatus.orElse(Collections.emptyList());
            log.debug(":getDraftAccounts: status: {}; business ids: {}", statuses, optionalBusinessUnitIds);

            List<DraftAccountEntity> entities = draftAccountTransactional
                .getDraftAccounts(optionalBusinessUnitIds.orElse(Collections.emptyList()), statuses,
                    submittedBys, notSubmitted, accountStatusDateFrom, accountStatusDateTo, source);

            log.debug(":getDraftAccounts: pre-auth summaries count: {}", entities.size());

            List<DraftAccountEntity> filtered = entities.stream()
                .filter(e -> userState.hasBusinessUnitUserWithAnyPermission(
                    e.getBusinessUnit().getBusinessUnitId(), FinesPermission.DRAFT_ACCOUNT_PERMISSIONS))
                .toList();

            log.debug(":getDraftAccounts: filtered summaries count: {}", filtered.size());
            filtered.forEach(draft -> log.debug(":getDraftAccounts: {}", draft.toString()));

            loggingService.logForMultipleGets(filtered, Action.GET, userState);

            return
                DraftAccountsResponseDto.builder()
                    .summaries(
                        filtered.stream()
                            .map(this::toSummaryDto)
                            .sorted(Comparator.comparing(DraftAccountSummaryDto::getDraftAccountId))
                            .toList()
                    ).build();
        } else {
            throw new PermissionNotAllowedException(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS);
        }
    }

    public DraftAccountsResponseDto countDraftAccounts(
        Optional<List<Short>> optionalBusinessUnitIds,
        Optional<List<DraftAccountStatus>> optionalStatus,
        Optional<List<String>> optionalSubmittedBys,
        Optional<List<String>> optionalNotSubmittedBys,
        Optional<LocalDate> accountStatusDateFrom,
        Optional<LocalDate> accountStatusDateTo,
        Optional<DraftAccountSource> source) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (!userState.anyBusinessUnitUserHasAnyPermission(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS)) {
            throw new PermissionNotAllowedException(FinesPermission.DRAFT_ACCOUNT_PERMISSIONS);
        }

        if (!featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
            source = source.or(() -> Optional.of(DraftAccountSource.MAC));
        }

        List<String> submittedBys = optionalSubmittedBys.orElse(Collections.emptyList());
        List<String> notSubmittedBys = optionalNotSubmittedBys.orElse(Collections.emptyList());

        if (!submittedBys.isEmpty() && !notSubmittedBys.isEmpty()) {
            throw new IllegalArgumentException(
                "Cannot include both 'submitted_by' and 'not_submitted_by' parameters.");
        }

        List<DraftAccountStatus> statuses = optionalStatus.orElse(Collections.emptyList());

        List<Short> requestedBusinessUnitIds = optionalBusinessUnitIds.orElseGet(() ->
            userState.getBusinessUnitUser().stream()
                .map(BusinessUnitUser::getBusinessUnitId)
                .toList()
        );

        List<Short> permittedBusinessUnitIds = requestedBusinessUnitIds.stream()
            .filter(businessUnitId -> userState.hasBusinessUnitUserWithAnyPermission(
                businessUnitId, FinesPermission.DRAFT_ACCOUNT_PERMISSIONS))
            .distinct()
            .toList();

        if (permittedBusinessUnitIds.isEmpty()) {
            return DraftAccountsResponseDto.countOnly(0);
        }

        long count = draftAccountTransactional.countDraftAccounts(
            permittedBusinessUnitIds,
            statuses,
            submittedBys,
            notSubmittedBys,
            accountStatusDateFrom,
            accountStatusDateTo,
            source
        );

        return DraftAccountsResponseDto.countOnly(Math.toIntExact(count));
    }

    public String deleteDraftAccount(long draftAccountId, boolean checkExisted) {
        try {
            boolean deleted =  draftAccountTransactional.deleteDraftAccount(draftAccountId, draftAccountTransactional);
            if (deleted) {
                log.debug(":deleteDraftAccount: Deleted Draft Account: {}", draftAccountId);
            }
        } catch (UnexpectedRollbackException | EntityNotFoundException ure) {
            if (checkExisted) {
                throw ure;
            }
        }
        return String.format(ACCOUNT_DELETED_MESSAGE_FORMAT, draftAccountId);
    }

    public List<DraftAccountResponseDto> searchDraftAccounts(DraftAccountSearchDto criteria) {
        return draftAccountTransactional.searchDraftAccounts(criteria)
            .stream()
            .map(draftAccountMapper::toResponseDto)
            .toList();
    }

    @Transactional
    public DraftAccountResponseDto submitDraftAccount(AddDraftAccountRequestDto dto) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.hasBusinessUnitUserWithPermission(dto.getBusinessUnitId(),
                                                        FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS)) {

            if (dto.getSource() == null) {
                if (featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)) {
                    throw new BadRequestException("Missing property source", "required property 'source' not found");
                } else {
                    dto.setSource(DraftAccountSource.MAC);
                }
            }

            if (dto.getSource() == DraftAccountSource.VPFPO && dto.getSourceReference() == null) {
                throw new BadRequestException("Missing property source_reference",
                    "source_reference cannot be blank when source is VPFPO");
            }

            jsonSchemaValidationService.validateOrError(dto.toJson(), ADD_DRAFT_ACCOUNT_REQUEST_JSON);
            refValidationServiceLocator.getService().validateReferences(dto.getBusinessUnitId(), dto.getAccount());
            BusinessUnitUser unitUser = getBusinessUnitUserOrThrow(userState, dto.getBusinessUnitId());
            DraftAccountEntity entity = draftAccountTransactional.submitDraftAccount(
                dto, unitUser.getBusinessUnitUserId(), userState.getDisplayName());
            log.debug(":submitDraftAccount: created in DB: {}", entity);

            loggingService.pdplForDraftAccount(entity, Action.SUBMIT, userState, shouldFailOnPdplError());

            return draftAccountMapper.toResponseDto(entity);

        } else {
            throw new PermissionNotAllowedException(
                dto.getBusinessUnitId(),
                FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        }

    }

    @Transactional
    public DraftAccountResponseDto replaceDraftAccount(Long draftAccountId, ReplaceDraftAccountRequestDto dto,
                                                       String ifMatch) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();

        if (userState.hasBusinessUnitUserWithPermission(dto.getBusinessUnitId(),
                                                        FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS)) {
            BusinessUnitUser unitUser = getBusinessUnitUserOrThrow(userState, dto.getBusinessUnitId());
            jsonSchemaValidationService.validateOrError(dto.toJson(), REPLACE_DRAFT_ACCOUNT_REQUEST_JSON);
            refValidationServiceLocator.getService().validateReferences(dto.getBusinessUnitId(), dto.getAccount());
            DraftAccountEntity replacedEntity = draftAccountTransactional
                .replaceDraftAccount(draftAccountId, dto, draftAccountTransactional, ifMatch,
                                     unitUser.getBusinessUnitUserId(), userState.getDisplayName());
            verifyUpdated(replacedEntity, dto, draftAccountId, "replaceDraftAccount");
            log.debug(":replaceDraftAccount: replaced with version: {}", replacedEntity.getVersion());

            loggingService.pdplForDraftAccount(replacedEntity, Action.REPLACE, userState, shouldFailOnPdplError());


            return draftAccountMapper.toResponseDto(replacedEntity);
        } else {
            throw new PermissionNotAllowedException(
                dto.getBusinessUnitId(),
                FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        }
    }

    public DraftAccountResponseDto updateDraftAccount(Long draftAccountId, UpdateDraftAccountRequestDto dto,
        String ifMatch) {

        UserState userState = userStateService.getUserStateV1FromSecurityContext();
        BusinessUnitUser businessUnitUser = getBusinessUnitUserAndCheckPermission(draftAccountId, userState);
        jsonSchemaValidationService.validateOrError(dto.toJson(), UPDATE_DRAFT_ACCOUNT_REQUEST_JSON);
        BigInteger updateVersion = extractBigInteger(ifMatch);
        boolean failOnPdplError = shouldFailOnPdplError();
        DraftAccountEntity updatedEntity = failOnPdplError
            ? transactionTemplate.execute(status -> updateAndLogDraftAccount(
                draftAccountId, dto, updateVersion, userState, businessUnitUser, true))
            : updateAndLogDraftAccount(draftAccountId, dto, updateVersion, userState, businessUnitUser, false);

        if (updatedEntity.getAccountStatus().isPublishingPending()) {
            log.info(":updateDraftAccount: publishing: ");
            DraftAccountEntity entity = accountPublishProxy.publishDefendantAccount(updatedEntity, businessUnitUser);
            logApprovalSuccess(businessUnitUser.getBusinessUnitId(), userState.getUserId(), draftAccountId,
                updatedEntity.getSubmittedBy());
            return draftAccountMapper.toResponseDto(entity);
        }

        return draftAccountMapper.toResponseDto(updatedEntity);
    }

    private DraftAccountEntity updateAndLogDraftAccount(Long draftAccountId, UpdateDraftAccountRequestDto dto,
        BigInteger updateVersion, UserState userState, BusinessUnitUser businessUnitUser, boolean failOnPdplError) {
        DraftAccountEntity updated = draftAccountTransactional.updateDraftAccount(draftAccountId, dto,
            updateVersion, userState, businessUnitUser.getBusinessUnitUserId(), userState.getDisplayName());
        if (failOnPdplError) {
            draftAccountRepository.flush();
        }
        verifyUpdated(updated, updateVersion, draftAccountId, "updateDraftAccount");
        loggingService.pdplForDraftAccount(updated, Action.RESUBMIT, userState, failOnPdplError);
        return updated;
    }

    private boolean shouldFailOnPdplError() {
        return featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1A_1_3, RELEASE_1A_1_3_ENABLED_PROPERTY, false);
    }

    // Note - PO-10671 - This change is to start strangling out the poor design of passing the business unit id in
    // as a parameter from the front end rather than deriving it from the data. However, the existing code throws an
    // exception if the business unit id passed in does not match, so we are 100% safe to use the correct
    // business unit id from the start.
    private BusinessUnitUser getBusinessUnitUserAndCheckPermission(Long draftAccountId, UserState userState) {

        return transactionTemplate.execute(status -> {
            DraftAccountEntity draftAccount = draftAccountRepository.findById(draftAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Draft Account not found with id: " + draftAccountId));
            Short businessUnitId = draftAccount.getBusinessUnit().getBusinessUnitId();

            Optional<BusinessUnitUser> unitUser = userState.getBusinessUnitUserForBusinessUnit(businessUnitId);
            log.info(":updateDraftAccount: unit user: {}", unitUser);

            if (!UserState.userHasPermission(unitUser, FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS)) {
                throw new PermissionNotAllowedException(FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS);
            }
            return unitUser.orElseThrow();
        });
    }

    private void logApprovalSuccess(Short buId, Long approverId, Long accountId, String submittedBy) {
        Map<String, Object> data = MapUtils.ofNullable("UserIdentifier", approverId,
            "DraftAccountIdentifier", accountId,
            "DraftAccountSubmittedByUserIdentifier", submittedBy);;
        securityEventLoggingService.logEvent(EVENT_ACCOUNT_APPROVAL, "Success", buId, "Approval",
            LocalDateTime.now(clock), data);
    }

    public DraftAccountResponseDto toGetResponseDto(DraftAccountEntity entity) {
        return draftAccountMapper.toResponseDto(entity);
    }

    public DraftAccountSummaryDto toSummaryDto(DraftAccountEntity entity) {
        return draftAccountMapper.toDto(entity);
    }

    private BusinessUnitUser getBusinessUnitUserOrThrow(UserState userState, Short businessUnitId) {
        return userState.getBusinessUnitUserForBusinessUnit(businessUnitId)
            .orElseThrow(() -> new PermissionNotAllowedException(businessUnitId,
                                                                FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS));
    }
}
