package uk.gov.hmcts.opal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.common.exceptions.standard.BadRequestException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.logging.SecurityEventLoggingService;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.controllers.util.UserStateUtil;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.DraftAccountResponseDto;
import uk.gov.hmcts.opal.dto.DraftAccountSummaryDto;
import uk.gov.hmcts.opal.dto.DraftAccountsResponseDto;
import uk.gov.hmcts.opal.dto.ReplaceDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.UpdateDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.search.DraftAccountSearchDto;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.mapper.DraftAccountMapper;
import uk.gov.hmcts.opal.repository.BusinessUnitRepository;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.service.opal.DraftAccountPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.DraftAccountPdplLoggingService.Action;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.gov.hmcts.opal.service.opal.jpa.DraftAccountTransactional;
import uk.gov.hmcts.opal.service.proxy.DraftAccountPublishProxy;
import uk.gov.hmcts.opal.service.reference.validation.DraftAccountReferenceValidationService;
import uk.gov.hmcts.opal.service.reference.validation.DraftAccountReferenceValidationServiceLocator;
import uk.gov.hmcts.opal.util.VersionUtils;

@ExtendWith(MockitoExtension.class)
class DraftAccountServiceTest {

    private static final LocalDate TIMELINE_STATUS_DATE = LocalDate.of(2026, Month.APRIL, 22);
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-04-22T00:00:00Z"), ZoneOffset.UTC);

    @Mock
    private BusinessUnitRepository businessUnitRepository;

    @Mock
    private UserStateService userStateService;

    @Spy
    private JsonSchemaValidationService jsonSchemaValidationService;

    @Mock
    private DraftAccountTransactional draftAccountTransactional;

    @Mock
    private DraftAccountReferenceValidationServiceLocator referenceValidationServiceLocator;

    @Mock
    private DraftAccountReferenceValidationService referenceValidationService;

    @Mock
    private DraftAccountMapper draftAccountMapper;

    @Mock
    private DraftAccountPublishProxy draftAccountPublishProxy;

    @Mock
    private DraftAccountPdplLoggingService pdplLoggingService;

    @Mock
    SecurityEventLoggingService securityEventLoggingService;

    @Mock
    private Clock clock;

    @Mock
    private DraftAccountRepository draftAccountRepository;

    @Mock
    private FeatureToggleApi featureToggleApi;

    @Spy
    private TransactionTemplate transactionTemplate = new StubTransactionTemplate();

    @InjectMocks
    private DraftAccountService draftAccountService;

    @BeforeEach
    void setupClock() {
        lenient().when(clock.instant()).thenReturn(FIXED_CLOCK.instant());
        lenient().when(clock.getZone()).thenReturn(FIXED_CLOCK.getZone());
    }

    @Test
    void testGetDraftAccount() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().businessUnit(
                BusinessUnitEntity.builder().businessUnitId((short)77).build())
            .build();
        when(draftAccountMapper.toResponseDto(draftAccountEntity))
            .thenReturn(DraftAccountResponseDto.builder().build());
        when(draftAccountTransactional.getDraftAccount(anyLong())).thenReturn(draftAccountEntity);
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        DraftAccountResponseDto result = draftAccountService.getDraftAccount(1);

        // Assert
        assertNotNull(result);
        verify(pdplLoggingService).pdplForDraftAccount(draftAccountEntity, Action.GET, userState, false);
    }

    @SuppressWarnings("unchecked")
    @Test
    void testGetDraftAccounts() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().businessUnit(
                BusinessUnitEntity.builder().businessUnitId((short)77).build())
            .build();
        when(draftAccountMapper.toDto(draftAccountEntity)).thenReturn(DraftAccountSummaryDto.builder().build());
        when(draftAccountTransactional.getDraftAccounts(
            List.of((short) 1),
            List.of(DraftAccountStatus.REJECTED),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.of(DraftAccountSource.MAC)
        )).thenReturn(List.of(draftAccountEntity));
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);

        // Act
        DraftAccountsResponseDto result = draftAccountService.getDraftAccounts(
            Optional.of(List.copyOf(Set.of((short) 1))), Optional.of(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            Optional.of(List.of()), Optional.of(List.of()), Optional.empty(), Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertNotNull(result);
        verify(pdplLoggingService).logForMultipleGets(List.of(draftAccountEntity), Action.GET, userState);
    }

    @Test
    void testCountDraftAccounts() {
        // Arrange
        short permittedBusinessUnitId = 77;
        List<DraftAccountStatus> statuses = List.of(DraftAccountStatus.REJECTED);
        var userState = UserStateUtil.permissionUser(
            permittedBusinessUnitId,
            FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS
        );
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(true);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(draftAccountTransactional.countDraftAccounts(
            eq(List.of(permittedBusinessUnitId)),
            eq(statuses),
            eq(List.of()),
            eq(List.of()),
            eq(Optional.empty()),
            eq(Optional.empty()),
            eq(Optional.empty())
        )).thenReturn(7L);

        // Act
        DraftAccountsResponseDto result = draftAccountService.countDraftAccounts(
            Optional.of(List.of(permittedBusinessUnitId, (short) 78)),
            Optional.of(statuses),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertEquals(7, result.getCount());
        assertNull(result.getSummaries());

        verify(draftAccountTransactional).countDraftAccounts(
            eq(List.of(permittedBusinessUnitId)),
            eq(statuses),
            eq(List.of()),
            eq(List.of()),
            eq(Optional.empty()),
            eq(Optional.empty()),
            eq(Optional.empty())
        );
        verify(pdplLoggingService, never()).logForMultipleGets(any(), any(), any());
    }

    @Test
    void testCountDraftAccounts_noPermittedRequestedBusinessUnits_returnsZero() {
        // Arrange
        var userState = UserStateUtil.permissionUser(
            (short) 77,
            FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS
        );
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        DraftAccountsResponseDto result = draftAccountService.countDraftAccounts(
            Optional.of(List.of((short) 78)),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertEquals(0, result.getCount());
        assertNull(result.getSummaries());

        verify(draftAccountTransactional, never())
            .countDraftAccounts(any(), any(), any(), any(), any(), any(), any());
        verify(pdplLoggingService, never()).logForMultipleGets(any(), any(), any());
    }

    @Test
    void testDefaultSourceFeatureFlagOff() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().businessUnit(
                BusinessUnitEntity.builder().businessUnitId((short)77).build())
            .build();
        when(draftAccountMapper.toDto(draftAccountEntity)).thenReturn(DraftAccountSummaryDto.builder().build());
        when(draftAccountTransactional.getDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.of(DraftAccountSource.MAC)
        ))
            .thenReturn(List.of(draftAccountEntity));
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);

        // Act
        DraftAccountsResponseDto result = draftAccountService.getDraftAccounts(
            Optional.of(List.copyOf(Set.of((short) 1))), Optional.of(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            Optional.of(List.of()), Optional.of(List.of()), Optional.empty(), Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertNotNull(result);
        verify(draftAccountTransactional).getDraftAccounts(
            eq(List.copyOf(Set.of((short) 1))),
            eq(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            eq(List.of()),
            eq(List.of()),
            eq(Optional.empty()),
            eq(Optional.empty()),
            eq(Optional.of(DraftAccountSource.MAC))
        );
    }

    @Test
    void testDefaultSourceFeatureFlagOn() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().businessUnit(
                BusinessUnitEntity.builder().businessUnitId((short)77).build())
            .build();
        when(draftAccountMapper.toDto(draftAccountEntity)).thenReturn(DraftAccountSummaryDto.builder().build());
        when(draftAccountTransactional.getDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty()
        )).thenReturn(List.of(draftAccountEntity));
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(true);

        // Act
        DraftAccountsResponseDto result = draftAccountService.getDraftAccounts(
            Optional.of(List.copyOf(Set.of((short) 1))), Optional.of(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            Optional.of(List.of()), Optional.of(List.of()),
            Optional.empty(), Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertNotNull(result);
        verify(draftAccountTransactional, times(1)).getDraftAccounts(
            eq(List.copyOf(Set.of((short) 1))),
            eq(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            eq(List.of()),
            eq(List.of()),
            eq(Optional.empty()),
            eq(Optional.empty()),
            eq(Optional.empty())
        );
    }

    @Test
    void testCountsDefaultSourceFeatureFlagOff() {
        // Arrange
        when(draftAccountTransactional.countDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.of(DraftAccountSource.MAC)
        )).thenReturn(7L);
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);

        // Act
        DraftAccountsResponseDto result = draftAccountService.countDraftAccounts(
            Optional.of(List.copyOf(Set.of((short) 1))), Optional.of(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            Optional.of(List.of()), Optional.of(List.of()), Optional.empty(), Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertNotNull(result);
        verify(draftAccountTransactional).countDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.of(DraftAccountSource.MAC)
        );
    }

    @Test
    void testCountsDefaultSourceFeatureFlagOn() {
        // Arrange
        when(draftAccountTransactional.countDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty()
        )).thenReturn(7L);
        var userState = UserStateUtil.allPermissionsUser();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(true);

        // Act
        DraftAccountsResponseDto result = draftAccountService.countDraftAccounts(
            Optional.of(List.copyOf(Set.of((short) 1))), Optional.of(List.copyOf(Set.of(DraftAccountStatus.REJECTED))),
            Optional.of(List.of()), Optional.of(List.of()), Optional.empty(), Optional.empty(),
            Optional.empty()
        );

        // Assert
        assertNotNull(result);
        verify(draftAccountTransactional).countDraftAccounts(
            List.copyOf(Set.of((short) 1)),
            List.copyOf(Set.of(DraftAccountStatus.REJECTED)),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty()
        );
    }

    @SuppressWarnings("unchecked")
    @Test
    void testSearchDraftAccounts() {
        // Arrange
        final String accountText = "myaccount";
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().account(accountText).build();
        when(draftAccountMapper.toResponseDto(draftAccountEntity)).thenReturn(
            DraftAccountResponseDto.builder().account(accountText).build()
        );
        when(draftAccountTransactional.searchDraftAccounts(any())).thenReturn(List.of(draftAccountEntity));

        // Act
        List<DraftAccountResponseDto> result = draftAccountService.searchDraftAccounts(
            DraftAccountSearchDto.builder().build());

        // Assert
        assertEquals(accountText, result.get(0).getAccount());
    }

    @Test
    void testSubmitDraftAccounts_success() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().build();
        when(draftAccountMapper.toResponseDto(draftAccountEntity))
            .thenReturn(DraftAccountResponseDto.builder().build());
        when(draftAccountTransactional.submitDraftAccount(any(), any(), any())).thenReturn(draftAccountEntity);
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);
        when(referenceValidationServiceLocator.getService()).thenReturn(referenceValidationService);
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .build();
        // Act
        DraftAccountResponseDto result = draftAccountService
            .submitDraftAccount(addDraftAccountDto);

        // Assert
        assertEquals(draftAccountEntity.getAccount(), result.getAccount());
        verify(referenceValidationService).validateReferences(
            addDraftAccountDto.getBusinessUnitId(),
            addDraftAccountDto.getAccount()
        );
        ArgumentCaptor<AddDraftAccountRequestDto> captor = ArgumentCaptor.forClass(AddDraftAccountRequestDto.class);
        verify(draftAccountTransactional, times(1)).submitDraftAccount(
            captor.capture(), eq("USER01"), eq("Normal User"));
        verify(pdplLoggingService).pdplForDraftAccount(draftAccountEntity, Action.SUBMIT, userState, false);
    }

    @Test
    void testSubmitDraftAccounts_failsWhenSourceIsvpfpoAndSourceRefIsBlank() {
        // Arrange
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .source(DraftAccountSource.VPFPO)
            .sourceReference(null)
            .build();

        // Act + Assert
        BadRequestException ex = assertThrows(
            BadRequestException.class,
            () -> draftAccountService.submitDraftAccount(addDraftAccountDto)
        );

        assertTrue(ex.getMessage().contains("source_reference cannot be blank when source is VPFPO"));
        verify(draftAccountTransactional, never()).submitDraftAccount(any(), any(), any());
    }

    @Test
    void testSubmitDraftAccounts_fail() {
        // Arrange
        Short businessUnitId = (short)1;
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId(businessUnitId)
            .accountType(DraftAccountType.FINE)
            .account(createAccountString())
            .build();
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.noPermissionsUser());

        // Act & Assert
        PermissionNotAllowedException ex = assertThrows(
            PermissionNotAllowedException.class,
            () -> draftAccountService.submitDraftAccount(addDraftAccountDto)
        );

        assertThat(ex.getPermission()).containsExactly(FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        assertThat(ex.getBusinessUnitId()).isEqualTo(businessUnitId);
    }

    @Test
    void testSubmitDraftAccounts_invalidHearingLanguage_rejectedBySchema() {
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString().replace("\"hearing_language\": \"EN\"", "\"hearing_language\": \"English\""))
            .accountType(DraftAccountType.FINE)
            .build();
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(
            UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS)
        );

        JsonSchemaValidationException ex = assertThrows(
            JsonSchemaValidationException.class,
            () -> draftAccountService.submitDraftAccount(addDraftAccountDto)
        );

        assertTrue(ex.getMessage().contains("hearing_language"));
        verify(draftAccountTransactional, never()).submitDraftAccount(any(), any(), any());
    }

    @Test
    void testSubmitDraftAccounts_defaultSourceFeatFlagOff() {
        // Arrange
        DraftAccountEntity draftAccountEntity = DraftAccountEntity.builder().build();
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .source(null)
            .build();
        when(draftAccountMapper.toResponseDto(draftAccountEntity))
            .thenReturn(DraftAccountResponseDto.builder().build());
        when(draftAccountTransactional
            .submitDraftAccount(addDraftAccountDto, "USER01","Normal User"))
            .thenReturn(draftAccountEntity);
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(false);
        when(referenceValidationServiceLocator.getService()).thenReturn(referenceValidationService);
        // Act
        draftAccountService.submitDraftAccount(addDraftAccountDto);

        // Assert
        ArgumentCaptor<AddDraftAccountRequestDto> captor = ArgumentCaptor.forClass(AddDraftAccountRequestDto.class);
        verify(draftAccountTransactional, times(1)).submitDraftAccount(
            captor.capture(), eq("USER01"), eq("Normal User"));
        assertThat(captor.getValue().getSource()).isEqualTo(DraftAccountSource.MAC);
    }

    @Test
    void testSubmitDraftAccounts_failsNullSourceFeatFlagOn() {
        // Arrange
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(featureToggleApi.isFeatureEnabled(eq(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))).thenReturn(true);
        AddDraftAccountRequestDto addDraftAccountDto = AddDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .source(null)
            .build();

        // Act + Assert
        BadRequestException ex = assertThrows(
            BadRequestException.class,
            () -> draftAccountService.submitDraftAccount(addDraftAccountDto)
        );

        assertTrue(ex.getMessage().contains("required property 'source' not found"));
        verify(draftAccountTransactional, never()).submitDraftAccount(any(), any(), any());
    }

    @Test
    void testDeleteDraftAccount_success() {
        // Act
        String result = draftAccountService.deleteDraftAccount(1, true);

        // Assert
        assertEquals(String.format(DraftAccountService.ACCOUNT_DELETED_MESSAGE_FORMAT, 1), result);
        verify(draftAccountTransactional).deleteDraftAccount(1L, draftAccountTransactional);
    }

    @Test
    void testDeleteDraftAccount_fail1() {
        // Arrange
        when(draftAccountTransactional.deleteDraftAccount(anyLong(), any())).thenThrow(
            new EntityNotFoundException("Draft Account not found with id: 1"));

        // Act & Assert
        EntityNotFoundException enfe = assertThrows(
            EntityNotFoundException.class, () -> draftAccountService
                .deleteDraftAccount(1, true)
        );
        assertEquals("Draft Account not found with id: 1", enfe.getMessage());
    }

    @Test
    void testReplaceDraftAccount_success() {
        // Arrange
        Long draftAccountId = 1L;
        DraftAccountEntity updatedAccount = DraftAccountEntity.builder()
            .draftAccountId(draftAccountId)
            .submittedBy("USER01")
            .submittedByName("Normal User")
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .accountStatus(DraftAccountStatus.RESUBMITTED)
            .timelineData(createTimelineDataString())
            .versionNumber(1L)
            .build();
        when(draftAccountMapper.toResponseDto(updatedAccount)).thenReturn(
            DraftAccountResponseDto.builder()
                .draftAccountId(draftAccountId)
                .submittedBy("USER01")
                .submittedByName("Normal User")
                .account(createAccountString())
                .accountType(DraftAccountType.FINE)
                .accountStatus(DraftAccountStatus.RESUBMITTED)
                .timelineData(createTimelineDataString())
                .build()
        );
        when(draftAccountTransactional.replaceDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(updatedAccount);
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(referenceValidationServiceLocator.getService()).thenReturn(referenceValidationService);
        ReplaceDraftAccountRequestDto replaceDto = ReplaceDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .account(createAccountString())
            .accountType(DraftAccountType.FINE)
            .version(BigInteger.valueOf(0L))
            .build();
        // Act
        DraftAccountResponseDto result = draftAccountService
            .replaceDraftAccount(draftAccountId, replaceDto, "");

        // Assert
        assertNotNull(result);
        assertEquals(draftAccountId, result.getDraftAccountId());
        assertEquals("USER01", result.getSubmittedBy());
        assertEquals("Normal User", result.getSubmittedByName());
        assertEquals(createAccountString(), result.getAccount());
        assertEquals(DraftAccountType.FINE, result.getAccountType());
        assertEquals(DraftAccountStatus.RESUBMITTED, result.getAccountStatus());
        assertEquals(createTimelineDataString(), result.getTimelineData());
        verify(referenceValidationService).validateReferences(
            replaceDto.getBusinessUnitId(),
            replaceDto.getAccount()
        );

        ArgumentCaptor<ReplaceDraftAccountRequestDto> captor =
            ArgumentCaptor.forClass(ReplaceDraftAccountRequestDto.class);
        verify(draftAccountTransactional).replaceDraftAccount(
            any(), captor.capture(), any(), any(), eq("USER01"), eq("Normal User"));

        verify(jsonSchemaValidationService).validateOrError(any(), any());
        verify(pdplLoggingService).pdplForDraftAccount(updatedAccount, Action.REPLACE, userState, false);
    }

    @Test
    void testReplaceDraftAccount_draftAccountNotFound() {
        // Arrange
        Long draftAccountId = 1L;
        ReplaceDraftAccountRequestDto replaceDto = ReplaceDraftAccountRequestDto.builder()
            .businessUnitId((short)1)
            .accountType(DraftAccountType.FINE)
            .account(createAccountString())
            .version(BigInteger.valueOf(0L))
            .build();
        when(draftAccountTransactional.replaceDraftAccount(any(), any(), any(), any(), any(), any())).thenThrow(
            new EntityNotFoundException("Draft Account not found with id: " + draftAccountId));
        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 1, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS));
        when(referenceValidationServiceLocator.getService()).thenReturn(referenceValidationService);

        // Act & Assert
        RuntimeException exception = assertThrows(RuntimeException.class, () -> draftAccountService
            .replaceDraftAccount(draftAccountId, replaceDto, "")
        );
        assertEquals("Draft Account not found with id: 1", exception.getMessage());
    }

    @Test
    void testReplaceDraftAccount_businessUnitMismatch() {
        // Arrange
        final Long draftAccountId = 1L;
        final DraftAccountEntity existingAccount = DraftAccountEntity.builder()
            .businessUnit(BusinessUnitEntity.builder().businessUnitId((short) 3).build())
            .versionNumber(0L)
            .build();
        final ReplaceDraftAccountRequestDto dto = ReplaceDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .accountType(DraftAccountType.FINE)
            .account(createAccountString())
            .version(BigInteger.valueOf(0L))
            .build();
        when(draftAccountTransactional.replaceDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(existingAccount);
        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 2, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS));
        when(referenceValidationServiceLocator.getService()).thenReturn(referenceValidationService);

        // Act & Assert
        assertThrows(ResourceConflictException.class, () -> draftAccountService
            .replaceDraftAccount(draftAccountId, dto, "")
        );
        verify(jsonSchemaValidationService).validateOrError(any(), any());
    }

    // This test isn't testing what it claims it is - the check for business unit mismatch
    // is done in DraftAccountTransactionalService, not here
    // The ResourceConflictException is thrown because of the Version number check
    @Test
    void testUpdateDraftAccount_businessUnitMismatch() {
        // Arrange
        BusinessUnitUser businessUnitUser = BusinessUnitUser.builder()
            .businessUnitId((short)1)
            .businessUnitUserId("USER01")
            .build();
        doReturn(businessUnitUser).doCallRealMethod().when(transactionTemplate).execute(any());
        Long draftAccountId = 1L;
        UpdateDraftAccountRequestDto updateDto = UpdateDraftAccountRequestDto.builder()
            .businessUnitId((short) 2)
            .accountStatus(DraftAccountStatus.SUBMITTED)
            .build();
        DraftAccountEntity existingAccount = DraftAccountEntity.builder()
            .businessUnit(BusinessUnitEntity.builder().businessUnitId((short) 3).build())
            .versionNumber(0L)
            .build();
        when(draftAccountTransactional.updateDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(existingAccount);
        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 2, FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS));

        // Act & Assert
        assertThrows(ResourceConflictException.class, () -> draftAccountService
            .updateDraftAccount(draftAccountId, updateDto, "0")
        );

        verify(securityEventLoggingService, never()).logEvent(any(), any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateDraftAccount_orchestratesCallsCorrectly() {
        // Arrange
        Long draftAccountId = 2000L;
        Short businessUnitId = 150;
        BigInteger version = BigInteger.valueOf(1L);
        UserState userState = UserStateUtil.permissionUser(businessUnitId,
            FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        BusinessUnitEntity businessUnit = mock(BusinessUnitEntity.class);
        when(businessUnit.getBusinessUnitId()).thenReturn(businessUnitId);
        DraftAccountEntity draftAccount = mock(DraftAccountEntity.class);
        when(draftAccount.getBusinessUnit()).thenReturn(businessUnit);
        when(draftAccountRepository.findById(draftAccountId)).thenReturn(Optional.of(draftAccount));

        UpdateDraftAccountRequestDto updateRequestDto = UpdateDraftAccountRequestDto.builder()
            .accountStatus(DraftAccountStatus.APPROVED)
            .reasonText("Its update time")
            .build();

        DraftAccountEntity updatedDraftAccount = mock(DraftAccountEntity.class);
        when(updatedDraftAccount.getAccountStatus()).thenReturn(DraftAccountStatus.APPROVED);
        when(draftAccountTransactional.updateDraftAccount(draftAccountId, updateRequestDto, version, userState,
            "USER01", userState.getDisplayName())).thenReturn(updatedDraftAccount);

        MockedStatic<VersionUtils> versionUtils = mockStatic(VersionUtils.class);
        versionUtils.when(() -> VersionUtils.extractBigInteger("1")).thenReturn(version);

        // Act
        draftAccountService.updateDraftAccount(draftAccountId, updateRequestDto, "1");

        // Assert
        verify(draftAccountTransactional, times(1))
            .updateDraftAccount(draftAccountId, updateRequestDto, version, userState,
                "USER01", userState.getDisplayName());
        versionUtils.verify(() ->
            VersionUtils.verifyUpdated(updatedDraftAccount, version, draftAccountId, "updateDraftAccount"));
        verify(pdplLoggingService, times(1)).pdplForDraftAccount(
            updatedDraftAccount, Action.RESUBMIT, userState, false);
        verify(draftAccountMapper, times(1)).toResponseDto(updatedDraftAccount);
        versionUtils.close();
    }

    @Test
    void testUpdateDraftAccount_publishPending() {
        // Arrange
        BusinessUnitUser businessUnitUser = BusinessUnitUser.builder()
            .businessUnitId((short)2)
            .businessUnitUserId("USER01")
            .build();
        doReturn(businessUnitUser).doCallRealMethod().when(transactionTemplate).execute(any());
        Long draftAccountId = 1L;
        final UpdateDraftAccountRequestDto updateDto = UpdateDraftAccountRequestDto.builder()
            .accountStatus(DraftAccountStatus.PUBLISHING_PENDING)
            .businessUnitId((short) 2)
            .build();
        final DraftAccountEntity updatedAccount = DraftAccountEntity.builder()
            .draftAccountId(draftAccountId)
            .accountStatus(DraftAccountStatus.PUBLISHING_PENDING)
            .validatedBy("USER01")
            .validatedByName("Normal User")
            .validatedDate(LocalDateTime.now())
            .submittedBy("Pablo")
            .accountSnapshot("{\"created_date\":\"2024-10-01T10:00:00Z\",\"approved_date\":\"2024-10-03T14:30:00Z\"}")
            .timelineData(createTimelineDataString())
            .versionNumber(1L)
            .build();
        when(draftAccountTransactional.updateDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(updatedAccount);
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        publishPending_success(updatedAccount, draftAccountId, updateDto, userState);

        // More Assert
        ArgumentCaptor<UpdateDraftAccountRequestDto> captor =
            ArgumentCaptor.forClass(UpdateDraftAccountRequestDto.class);
        verify(draftAccountTransactional).updateDraftAccount(
            any(), captor.capture(), any(), any(), eq("USER01"), eq("Normal User"));

        verify(jsonSchemaValidationService).validateOrError(any(), any());
        verify(securityEventLoggingService, times(1)).logEvent(
            "Business Function - Approval of Draft Account",
            "Success",
            (short) 2,
            "Approval",
            LocalDateTime.of(2026, Month.APRIL, 22, 0, 0),
            Map.of(
                "UserIdentifier", 1L,
                "DraftAccountIdentifier", draftAccountId,
                "DraftAccountSubmittedByUserIdentifier", "Pablo"
            )
        );

        verify(jsonSchemaValidationService).validateOrError(any(), any());
        verify(pdplLoggingService).pdplForDraftAccount(updatedAccount, Action.RESUBMIT, userState, false);
    }

    @Test
    void doesNotPublishWhenDraftAccountLoggingFails() {
        // Arrange
        long draftAccountId = 1L;
        short businessUnitId = 2;
        UserState userState = UserStateUtil.permissionUser(businessUnitId,
            FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(businessUnitId).build();
        when(draftAccountRepository.findById(draftAccountId))
            .thenReturn(Optional.of(DraftAccountEntity.builder().businessUnit(businessUnit).build()));
        DraftAccountEntity updated = DraftAccountEntity.builder()
            .accountStatus(DraftAccountStatus.PUBLISHING_PENDING)
            .versionNumber(1L)
            .build();
        when(draftAccountTransactional.updateDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(updated);
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            "release-1a-1-3", "launchdarkly.default-flag-values.release-1a-1-3", false)).thenReturn(true);
        doThrow(new PdplLoggingException("queue unavailable")).when(pdplLoggingService)
            .pdplForDraftAccount(updated, Action.RESUBMIT, userState, true);
        UpdateDraftAccountRequestDto request = UpdateDraftAccountRequestDto.builder()
            .accountStatus(DraftAccountStatus.PUBLISHING_PENDING)
            .businessUnitId(businessUnitId)
            .build();

        // Act
        assertThrows(PdplLoggingException.class,
            () -> draftAccountService.updateDraftAccount(draftAccountId, request, "0"));

        // Assert
        verify(draftAccountPublishProxy, never()).publishDefendantAccount(any(), any());
    }

    @Test
    void testUpdateDraftAccount_rejected_preservesValidatedBy() {
        // This test isn't testing what it claims it is. The test for this should be on the
        // draftAccountTransactional - should we delete ?
        BusinessUnitUser businessUnitUser = BusinessUnitUser.builder()
            .businessUnitId((short)2)
            .businessUnitUserId("USER01")
            .build();
        doReturn(businessUnitUser).doCallRealMethod().when(transactionTemplate).execute(any());
        Long draftAccountId = 1L;
        UpdateDraftAccountRequestDto updateDto = UpdateDraftAccountRequestDto.builder()
            .accountStatus(DraftAccountStatus.REJECTED)
            .businessUnitId((short) 2)
            .build();
        DraftAccountEntity updatedAccount = DraftAccountEntity.builder()
            .draftAccountId(draftAccountId)
            .accountStatus(DraftAccountStatus.REJECTED)
            .validatedBy("PATCH002_REVIEWER")
            .validatedByName("Laura Reviewer")
            .timelineData(createTimelineDataString())
            .versionNumber(1L)
            .build();
        var userState = UserStateUtil.permissionUser((short) 2, FinesPermission.CHECK_VALIDATE_DRAFT_ACCOUNTS);

        when(draftAccountTransactional.updateDraftAccount(any(), any(), any(), any(), any(), any()))
            .thenReturn(updatedAccount);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(draftAccountMapper.toResponseDto(updatedAccount)).thenReturn(
            DraftAccountResponseDto.builder()
                .draftAccountId(draftAccountId)
                .accountStatus(DraftAccountStatus.REJECTED)
                .validatedBy("PATCH002_REVIEWER")
                .validatedByName("Laura Reviewer")
                .timelineData(updatedAccount.getTimelineData())
                .build()
        );

        DraftAccountResponseDto result = draftAccountService
            .updateDraftAccount(draftAccountId, updateDto, "0");

        assertNotNull(result);
        assertEquals("PATCH002_REVIEWER", result.getValidatedBy());
        assertEquals("Laura Reviewer", result.getValidatedByName());

        ArgumentCaptor<UpdateDraftAccountRequestDto> captor =
            ArgumentCaptor.forClass(UpdateDraftAccountRequestDto.class);
        verify(draftAccountTransactional).updateDraftAccount(
            any(), captor.capture(), any(), any(), eq("USER01"), eq("Normal User"));

        verify(draftAccountPublishProxy, never()).publishDefendantAccount(any(), any());
        verify(pdplLoggingService).pdplForDraftAccount(updatedAccount, Action.RESUBMIT, userState, false);
        verify(jsonSchemaValidationService).validateOrError(any(), any());
    }

    private void publishPending_success(DraftAccountEntity updatedAccount, Long draftAccountId,
        UpdateDraftAccountRequestDto updateDto, UserState userState) {

        DraftAccountEntity publishedAccount = DraftAccountEntity.builder()
            .draftAccountId(draftAccountId)
            .accountStatus(DraftAccountStatus.PUBLISHED)
            .validatedBy("USER01")
            .validatedByName("Normal User")
            .validatedDate(updatedAccount.getValidatedDate())
            .submittedBy(updatedAccount.getSubmittedBy())
            .accountSnapshot(updatedAccount.getAccountSnapshot())
            .timelineData(updatedAccount.getTimelineData())
            .versionNumber(updatedAccount.getVersionNumber() + 1)
            .build();

        when(draftAccountPublishProxy.publishDefendantAccount(any(), any())).thenReturn(publishedAccount);
        when(draftAccountMapper.toResponseDto(publishedAccount)).thenReturn(
            DraftAccountResponseDto.builder()
                .draftAccountId(draftAccountId)
                .accountStatus(DraftAccountStatus.PUBLISHED)
                .validatedBy("USER01")
                .validatedByName("Normal User")
                .validatedDate(updatedAccount.getValidatedDate().atOffset(java.time.ZoneOffset.UTC))
                .accountSnapshot(updatedAccount.getAccountSnapshot())
                .timelineData(updatedAccount.getTimelineData())
                .build()
        );

        // Act
        DraftAccountResponseDto result = draftAccountService
            .updateDraftAccount(draftAccountId, updateDto, "0");

        // Assert
        assertNotNull(result);
        assertEquals(draftAccountId, result.getDraftAccountId());
        assertEquals(DraftAccountStatus.PUBLISHED, result.getAccountStatus());
        assertEquals("USER01", result.getValidatedBy());
        assertEquals("Normal User", result.getValidatedByName());
        assertNotNull(result.getValidatedDate());
        assertTrue(result.getAccountSnapshot().contains("approved_date"));
        assertEquals(createTimelineDataString(), result.getTimelineData());
        verify(pdplLoggingService).pdplForDraftAccount(updatedAccount, Action.RESUBMIT, userState, false);
    }

    private String createTimelineDataString() {
        return """
            [{
                         "username": "johndoe123",
                         "status": "Active",
                         "status_date": "2023-11-01",
                         "reason_text": "Account successfully activated after review."
                     },
                     {
                         "username": "janedoe456",
                         "status": "Pending",
                         "status_date": "2023-12-05",
                         "reason_text": "Awaiting additional documentation for verification."
                     },
                     {
                         "username": "mikebrown789",
                         "status": "Suspended",
                         "status_date": "2023-10-15",
                         "reason_text": "Violation of terms of service."
                     }]
            """;
    }

    private void assertGeneratedTimeline(String timelineData, DraftAccountStatus status, String reasonText) {
        assertThat(timelineData)
            .contains("\"username\" : \"normal@users.com\"")
            .contains("\"user_id\" : \"USER01\"")
            .contains("\"status\" : \"" + status.getLabel() + "\"")
            .contains("\"status_date\" : \"" + TIMELINE_STATUS_DATE + "\"")
            .doesNotContain("johndoe123");

        if (reasonText == null) {
            assertThat(timelineData).doesNotContain("\"reason_text\"");
        } else {
            assertThat(timelineData).contains("\"reason_text\" : \"" + reasonText + "\"");
        }
    }

    private String createAccountString() {
        return """
            {
                    "account_type": "Fine",
                    "defendant_type": "Adult",
                    "originator_name": "Police Force",
                    "originator_id": 12345,
                    "originator_type": "NEW",
                    "enforcement_court_id": 101,
                    "collection_order_made": true,
                    "collection_order_made_today": false,
                    "payment_card_request": true,
                    "account_sentence_date": "2023-12-01",
                    "defendant": {
                        "company_flag": false,
                        "title": "Mr",
                        "surname": "Doe",
                        "forenames": "John",
                        "dob": "1985-04-15",
                        "address_line_1": "123 Elm Street",
                        "address_line_2": "Suite 45",
                        "post_code": "AB1 2CD",
                        "telephone_number_home": "0123456789",
                        "telephone_number_mobile": "07712345678",
                        "email_address_1": "john.doe@example.com",
                        "national_insurance_number": "AB123456C",
                        "nationality_1": "British",
                        "occupation": "Engineer",
                        "debtor_detail": {
                            "document_language": "EN",
                            "hearing_language": "EN",
                            "vehicle_make": "Toyota",
                            "vehicle_registration_mark": "ABC123",
                            "aliases": [
                                {
                                    "alias_forenames": "Jon",
                                    "alias_surname": "Smith"
                                }
                            ]
                        }
                    },
                    "offences": [
                        {
                            "date_of_sentence": "2023-11-15",
                            "imposing_court_id": 202,
                            "offence_id": 1234,
                            "impositions": [
                                {
                                    "result_id": "1",
                                    "amount_imposed": 500.0,
                                    "amount_paid": 200.0,
                                    "major_creditor_id": 999
                                }
                            ]
                        }
                    ],
                    "payment_terms": {
                        "payment_terms_type_code": "P",
                        "effective_date": "2023-11-01",
                        "instalment_period": "M",
                        "lump_sum_amount": 1000.0,
                        "instalment_amount": 200.0,
                        "default_days_in_jail": 5
                    },
                    "account_notes": [
                        {
                            "account_note_serial": 1,
                            "account_note_text": "Defendant requested an installment plan.",
                            "note_type": "AC"
                        }
                    ]
               }
            """;
    }

    private static class StubTransactionTemplate extends TransactionTemplate {
        @Override
        public <T extends @Nullable Object> T execute(TransactionCallback<T> callback) throws TransactionException {
            return callback.doInTransaction(new SimpleTransactionStatus());
        }
    }
}
