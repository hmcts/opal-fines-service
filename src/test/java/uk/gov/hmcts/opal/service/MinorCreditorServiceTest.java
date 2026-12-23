package uk.gov.hmcts.opal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.controllers.util.UserStateUtil;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryItemType;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.exception.UnprocessableException;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountResponseMinorCreditorPayment;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchResultMinorCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountsSearchResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorSearchRequest;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.generated.model.PayByBacsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentHoldCommon;
import uk.gov.hmcts.opal.service.opal.MinorCreditorHistoryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorSearchPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.MinorCreditorSummaryPdplLoggingService;
import uk.gov.hmcts.opal.service.proxy.MinorCreditorSearchProxy;

@ExtendWith(MockitoExtension.class)
class MinorCreditorServiceTest {

    @Mock
    private UserStateService userStateService;

    @Mock
    private MinorCreditorSearchProxy minorCreditorSearchProxy;

    @Mock
    private MinorCreditorSummaryPdplLoggingService minorCreditorSummaryPdplLoggingService;

    @Mock
    MinorCreditorHistoryPdplLoggingService historyPdplLoggingService;

    @Mock
    MinorCreditorPdplLoggingService pdplLoggingService;

    @Mock
    MinorCreditorSearchPdplLoggingService searchPdplLoggingService;

    @InjectMocks
    private MinorCreditorService minorCreditorService;

    @Test
    void testPostSearchMinorCreditors() {
        // Arrange
        MinorCreditorAccountsSearchResponse minorCreditorAccountsSearchResponse = MinorCreditorAccountsSearchResponse
            .builder().count(1).creditorAccounts(List.of(MinorCreditorAccountSearchResultMinorCreditor.builder()
                .creditorAccountId("101").organisation(false).surname("SearchCreditor").build())).build();

        when(minorCreditorSearchProxy.searchMinorCreditors(any())).thenReturn(minorCreditorAccountsSearchResponse);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());

        // Act
        MinorCreditorAccountsSearchResponse result = minorCreditorService
            .searchMinorCreditors(MinorCreditorSearchRequest.builder().build());

        // Assert
        assertSame(minorCreditorAccountsSearchResponse, result);
        assertThat(result.getCount()).isEqualTo(1);
        assertThat(result.getCreditorAccounts().getFirst().getSurname()).isEqualTo("SearchCreditor");
        InOrder order = inOrder(minorCreditorSearchProxy, searchPdplLoggingService);
        order.verify(minorCreditorSearchProxy).searchMinorCreditors(any());
        order.verify(searchPdplLoggingService).logSearchResults(any(), eq(result));
    }

    @Test
    void searchLoggingFailurePropagates() {
        MinorCreditorAccountsSearchResponse response = MinorCreditorAccountsSearchResponse.builder().count(1).build();
        UserState userState = UserStateUtil.allFinesPermissionUser();
        PdplLoggingException failure = new PdplLoggingException("Queue unavailable");
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.searchMinorCreditors(any())).thenReturn(response);
        doThrow(failure).when(searchPdplLoggingService).logSearchResults(userState, response);

        assertSame(failure, assertThrows(PdplLoggingException.class,
            () -> minorCreditorService.searchMinorCreditors(MinorCreditorSearchRequest.builder().build())));
    }

    @Test
    void failedSearchDoesNotLog() {
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());
        when(minorCreditorSearchProxy.searchMinorCreditors(any()))
            .thenThrow(new IllegalStateException("Search failed"));

        assertThrows(IllegalStateException.class,
            () -> minorCreditorService.searchMinorCreditors(MinorCreditorSearchRequest.builder().build()));

        verifyNoInteractions(searchPdplLoggingService);
    }

    @Test
    void invalidSearchDoesNotSearchOrLog() {
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());
        MinorCreditorSearchRequest request = MinorCreditorSearchRequest.builder()
            .accountNumber("12345678")
            .creditor(MinorCreditorAccountSearchCreditor.builder().surname("Smith").build())
            .build();

        assertThrows(IllegalArgumentException.class, () -> minorCreditorService.searchMinorCreditors(request));

        verifyNoInteractions(minorCreditorSearchProxy, searchPdplLoggingService);
    }

    @Test
    void testGetMinorCreditorAccountHeaderSummary() {
        // Arrange
        long id = 123L;
        MinorCreditorAccountHeaderSummaryResponse response = new MinorCreditorAccountHeaderSummaryResponse();

        when(minorCreditorSearchProxy.getHeaderSummary(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());

        // Act
        MinorCreditorAccountHeaderSummaryResponse result =
            minorCreditorService.getMinorCreditorAccountHeaderSummary(id);

        // Assert
        assertNotNull(result);
        assertEquals(response, result);
        verify(minorCreditorSearchProxy).getHeaderSummary(eq(id));
    }

    @Test
    void testGetMinorCreditorAccountHeaderSummary_permissionNotAllowed() {
        // Arrange
        UserState noPermissionUser = mock(UserState.class);
        when(noPermissionUser.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(noPermissionUser);

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
                () -> minorCreditorService.getMinorCreditorAccountHeaderSummary(123L)
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
    }

    @Test
    void testGetMinorCreditorAccountHeaderSummary_organisationDoesNotTriggerLogging() {
        long id = 123L;
        MinorCreditorAccountHeaderSummaryResponse response = MinorCreditorAccountHeaderSummaryResponse.builder()
            .party(PartyDetailsCommon.builder()
                .organisationFlag(true)
                .build())
            .build();

        when(minorCreditorSearchProxy.getHeaderSummary(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());

        minorCreditorService.getMinorCreditorAccountHeaderSummary(id);

        verify(minorCreditorSummaryPdplLoggingService, never()).logIndividualMinorCreditorSummary(123L,
            UserState.builder().build(), response);
    }

    @Test
    void testGetMinorCreditorAccountHeaderSummary_logsIndividualMinorCreditorAccounts() {
        long id = 123L;
        MinorCreditorAccountHeaderSummaryResponse response = MinorCreditorAccountHeaderSummaryResponse.builder()
            .party(PartyDetailsCommon.builder()
                .organisationFlag(false)
                .build())
            .build();

        when(minorCreditorSearchProxy.getHeaderSummary(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());

        minorCreditorService.getMinorCreditorAccountHeaderSummary(id);

        verify(minorCreditorSearchProxy).getHeaderSummary(id);
        verify(minorCreditorSummaryPdplLoggingService).logIndividualMinorCreditorSummary(123L,
            UserStateUtil.allFinesPermissionUser(), response);
    }

    @Test
    void testGetMinorCreditorAccountHeaderSummary_propagatesFailure() {
        long id = 123L;
        MinorCreditorAccountHeaderSummaryResponse response = MinorCreditorAccountHeaderSummaryResponse.builder()
            .party(PartyDetailsCommon.builder()
                .organisationFlag(false)
                .build())
            .build();

        when(minorCreditorSearchProxy.getHeaderSummary(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());
        doThrow(new PdplLoggingException("BOOM")).when(minorCreditorSummaryPdplLoggingService)
            .logIndividualMinorCreditorSummary(123L, UserStateUtil.allFinesPermissionUser(), response);

        assertThatThrownBy(() -> minorCreditorService.getMinorCreditorAccountHeaderSummary(id))
            .isInstanceOf(PdplLoggingException.class)
            .hasMessageContaining("BOOM");
    }

    @Test
    void testGetMinorCreditorAccount() {
        // Arrange
        Long id = 123L;
        MinorCreditorAccountResponse response = responseWithBacsDetails();
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS,
            FinesPermission.VIEW_CREDITOR_BACS
        );

        when(minorCreditorSearchProxy.getMinorCreditorAccount(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        MinorCreditorAccountResponse result = minorCreditorService.getMinorCreditorAccount(id);

        // Assert
        assertNotNull(result);
        assertEquals(response, result);
        assertEquals(true, result.getPayment().getPayByBacs());
        assertEquals("123456", result.getPayment().getSortCode());
        verify(minorCreditorSearchProxy).getMinorCreditorAccount(id);
        verify(pdplLoggingService).logIndividualMinorCreditor(userState, response);
    }

    @Test
    void testGetMinorCreditorAccount_permissionNotAllowed() {
        // Arrange
        UserState noPermissionUser = mock(UserState.class);
        when(noPermissionUser.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(noPermissionUser);

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.getMinorCreditorAccount(123L)
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(minorCreditorSearchProxy, pdplLoggingService);
    }

    @Test
    void getMinorCreditorHistory_withPermission_delegatesToProxy() {
        // Arrange
        Long id = 123L;
        LocalDate dateFrom = LocalDate.of(2026, Month.JANUARY, 1);
        LocalDate dateTo = LocalDate.of(2026, Month.JANUARY, 31);
        List<String> itemTypes = List.of("amendment", "note");
        GetMinorCreditorHistoryResponse response = GetMinorCreditorHistoryResponse.builder()
            .version(BigInteger.ONE)
            .build();
        UserState userState = UserStateUtil.permissionUser(
            (short) 10, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorHistory(eq(id), any(MinorCreditorHistoryFilters.class)))
            .thenReturn(response);

        // Act
        GetMinorCreditorHistoryResponse result =
            minorCreditorService.getMinorCreditorHistory(id, dateFrom, dateTo, itemTypes);

        // Assert
        assertEquals(response, result);
        ArgumentCaptor<MinorCreditorHistoryFilters> filtersCaptor =
            ArgumentCaptor.forClass(MinorCreditorHistoryFilters.class);
        InOrder responseOrder = inOrder(minorCreditorSearchProxy, historyPdplLoggingService);
        verify(userStateService).getUserStateV1FromSecurityContext();
        responseOrder.verify(minorCreditorSearchProxy).getMinorCreditorHistory(eq(id), filtersCaptor.capture());
        responseOrder.verify(historyPdplLoggingService).logHistoryItems(userState, response);
        assertEquals(LocalDateTime.of(2026, Month.JANUARY, 1, 0, 0),
            filtersCaptor.getValue().postedFromInclusive());
        assertEquals(LocalDateTime.of(2026, Month.FEBRUARY, 1, 0, 0),
            filtersCaptor.getValue().postedToExclusive());
        assertThat(filtersCaptor.getValue().itemTypes()).containsExactlyInAnyOrder(
            MinorCreditorHistoryItemType.AMENDMENT,
            MinorCreditorHistoryItemType.NOTE
        );
    }

    @Test
    void getMinorCreditorHistory_withoutPermission_throwsPermissionNotAllowed() {
        // Arrange
        UserState noPermissionUser = mock(UserState.class);
        when(noPermissionUser.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(noPermissionUser);

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.getMinorCreditorHistory(
                123L, LocalDate.of(2026, Month.JANUARY, 1), null, List.of("note"))
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(minorCreditorSearchProxy);
    }

    @Test
    void getMinorCreditorHistory_authFailure_propagatesAndDoesNotDelegate() {
        // Arrange
        RuntimeException expected = new RuntimeException("auth failed");
        when(userStateService.getUserStateV1FromSecurityContext()).thenThrow(expected);

        // Act
        RuntimeException result = assertThrows(
            RuntimeException.class,
            () -> minorCreditorService.getMinorCreditorHistory(123L, null, null, null)
        );

        // Assert
        assertSame(expected, result);
        verifyNoInteractions(minorCreditorSearchProxy);
    }

    @Test
    void getMinorCreditorHistory_invalidItemType_throwsIllegalArgumentException() {
        // Arrange
        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 10, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS));

        // Act & Assert
        IllegalArgumentException result = assertThrows(
            IllegalArgumentException.class,
            () -> minorCreditorService.getMinorCreditorHistory(
                123L, null, null, List.of("payment"))
        );
        assertEquals("itemTypes must contain only amendment, financial, note", result.getMessage());
        verifyNoInteractions(minorCreditorSearchProxy);
    }

    @Test
    void getMinorCreditorHistory_dateFromAfterDateTo_throwsIllegalArgumentException() {
        // Arrange
        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(UserStateUtil.permissionUser((short) 10, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS));

        // Act & Assert
        IllegalArgumentException result = assertThrows(
            IllegalArgumentException.class,
            () -> minorCreditorService.getMinorCreditorHistory(
                123L,
                LocalDate.of(2026, Month.FEBRUARY, 1),
                LocalDate.of(2026, Month.JANUARY, 31),
                null)
        );
        assertEquals("dateFrom must be on or before dateTo", result.getMessage());
        verifyNoInteractions(minorCreditorSearchProxy);
    }

    @Test
    void testGetMinorCreditorAccount_withoutBacsPermission_redactsBacsFields() {
        // Arrange
        Long id = 123L;
        UserState userState = UserStateUtil.permissionUser((short) 10, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        MinorCreditorAccountResponse response = responseWithBacsDetails();

        when(minorCreditorSearchProxy.getMinorCreditorAccount(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        MinorCreditorAccountResponse result = minorCreditorService.getMinorCreditorAccount(id);

        // Assert
        assertNotNull(result);
        assertNotNull(result.getPayment());
        assertEquals(true, result.getPayment().getPayByBacs());
        assertEquals(null, result.getPayment().getSortCode());
        assertEquals(null, result.getPayment().getAccountNumber());
        assertEquals(null, result.getPayment().getAccountName());
        assertEquals(null, result.getPayment().getAccountReference());
        assertEquals(false, result.getPayment().getHoldPayment());
    }

    @Test
    void testGetMinorCreditorAccount_withBacsPermission_preservesBacsFields() {
        // Arrange
        Long id = 123L;
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS,
            FinesPermission.VIEW_CREDITOR_BACS
        );
        MinorCreditorAccountResponse response = responseWithBacsDetails();

        when(minorCreditorSearchProxy.getMinorCreditorAccount(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        MinorCreditorAccountResponse result = minorCreditorService.getMinorCreditorAccount(id);

        // Assert
        assertNotNull(result);
        assertNotNull(result.getPayment());
        assertEquals(true, result.getPayment().getPayByBacs());
        assertEquals("123456", result.getPayment().getSortCode());
        assertEquals("12345678", result.getPayment().getAccountNumber());
        assertEquals("Test Name", result.getPayment().getAccountName());
        assertEquals("REF123", result.getPayment().getAccountReference());
        assertEquals(false, result.getPayment().getHoldPayment());
    }

    @Test
    void testGetMinorCreditorAccount_withBacsPermissionInDifferentBusinessUnit_redactsBacsFields() {
        // Arrange
        Long id = 123L;
        UserState userState = UserStateUtil.permissionUser(
            (short) 20,
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS,
            FinesPermission.VIEW_CREDITOR_BACS
        );
        MinorCreditorAccountResponse response = responseWithBacsDetails();

        when(minorCreditorSearchProxy.getMinorCreditorAccount(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        MinorCreditorAccountResponse result = minorCreditorService.getMinorCreditorAccount(id);

        // Assert
        assertNotNull(result);
        assertNotNull(result.getPayment());
        assertEquals(true, result.getPayment().getPayByBacs());
        assertEquals(null, result.getPayment().getSortCode());
        assertEquals(null, result.getPayment().getAccountNumber());
        assertEquals(null, result.getPayment().getAccountName());
        assertEquals(null, result.getPayment().getAccountReference());
        assertEquals(false, result.getPayment().getHoldPayment());
    }

    @Test
    void testGetMinorCreditorAccount_missingBusinessUnitLookup_redactsBacsFields() {
        // Arrange
        Long id = 123L;
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS,
            FinesPermission.VIEW_CREDITOR_BACS
        );
        MinorCreditorAccountResponse response = responseWithBacsDetails();
        response.setBusinessUnitId(null);

        when(minorCreditorSearchProxy.getMinorCreditorAccount(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        // Act
        MinorCreditorAccountResponse result = minorCreditorService.getMinorCreditorAccount(id);

        // Assert
        assertNotNull(result);
        assertNotNull(result.getPayment());
        assertEquals(true, result.getPayment().getPayByBacs());
        assertEquals(null, result.getPayment().getSortCode());
        assertEquals(null, result.getPayment().getAccountNumber());
        assertEquals(null, result.getPayment().getAccountName());
        assertEquals(null, result.getPayment().getAccountReference());
        assertEquals(false, result.getPayment().getHoldPayment());
    }

    @Test
    void testGetMinorCreditorAccountAtAGlance() {
        // Arrange
        Long id = 123L;
        MinorCreditorAccountAtAGlanceResponse response = new MinorCreditorAccountAtAGlanceResponse();

        when(minorCreditorSearchProxy.getMinorCreditorAtAGlance(id)).thenReturn(response);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(UserStateUtil.allFinesPermissionUser());

        // Act
        MinorCreditorAccountAtAGlanceResponse result =
            minorCreditorService.getMinorCreditorAtAGlance(id);

        // Assert
        assertNotNull(result);
        assertEquals(response, result);
        verify(minorCreditorSearchProxy).getMinorCreditorAtAGlance(eq(id));
    }

    @Test
    void testGetMinorCreditorAccountAtAGlance_permissionNotAllowed() {
        // Arrange
        UserState noPermissionUser = mock(UserState.class);
        when(noPermissionUser.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(noPermissionUser);

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.getMinorCreditorAtAGlance(123L)
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
    }

    @Test
    void testPermissionNotAllowedException() {
        // Arrange
        UserState noPermissionUser = mock(UserState.class);
        when(noPermissionUser.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(noPermissionUser);

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.searchMinorCreditors(MinorCreditorSearchRequest
                .builder().build())
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(minorCreditorSearchProxy, searchPdplLoggingService);
    }

    @Test
    void updateMinorCreditorAccount_missingEtag_throwsConflict() {
        PatchMinorCreditorAccountRequest request = validPatchRequest();

        assertThrows(
            ResourceConflictException.class, () ->
                minorCreditorService.updateMinorCreditorAccount(1L, request, null, "10")
        );
    }

    @Test
    void updateMinorCreditorAccount_partyDetailsOmittedWithAddressAndHold_isAllowed() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .address(new AddressDetailsCommon())
            .paymentHold(new PaymentHoldCommon().holdPayment(true));

        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10))).thenReturn(new MinorCreditorAccountResponse());
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(true));

        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10));
    }

    @Test
    void updateMinorCreditorAccount_addressOmittedWithPartyDetailsAndHold_isAllowed() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(true));

        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10))).thenReturn(new MinorCreditorAccountResponse());
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(true));

        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10));
    }

    @Test
    void updateMinorCreditorAccount_missingBusinessUnit_throwsPermissionNotAllowed() {
        // Arrange
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(mock(UserState.class));

        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(true))
            .address(new AddressDetailsCommon())
            .payByBacs(new PayByBacsCommon().payByBacs(false));

        // Act & Assert
        PermissionNotAllowedException ex = Assertions.assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, null)
        );

        assertThat(ex.getPermission()).containsExactly(FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        assertThat(ex.getBusinessUnitId()).isEqualTo(null);

    }

    @Test
    void updateMinorCreditorAccount_blankBusinessUnitUserId_fallsBackToUsername() {
        // Arrange
        UserState userState = mock(UserState.class);
        when(userState.hasBusinessUnitUserWithPermission((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR))
            .thenReturn(true);
        when(userState.hasBusinessUnitUserWithPermission((short) 10,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD))
            .thenReturn(true);
        when(userState.getUserName()).thenReturn("test.user@hmcts.net");
        when(userState.getBusinessUnitUserForBusinessUnit((short) 10)).thenReturn(Optional.of(
            BusinessUnitUser.builder()
                .businessUnitUserId(" ")
                .businessUnitId((short) 10)
                .build()
        ));

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(true));

        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), any(), eq(BigInteger.ONE), any(),
            any(), anyShort()))
            .thenReturn(new MinorCreditorAccountResponse());

        PatchMinorCreditorAccountRequest request = validPatchRequest();

        // Act
        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        // Assert
        ArgumentCaptor<String> postedByCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> postedByNameCaptor = ArgumentCaptor.forClass(String.class);
        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE),
            postedByCaptor.capture(), postedByNameCaptor.capture(), eq(Short.valueOf("10")));
        assertEquals("test.user@hmcts.net", postedByCaptor.getValue());
        assertEquals("test.user@hmcts.net", postedByNameCaptor.getValue());
    }

    @Test
    void updateMinorCreditorAccount_creditorDetailsChangeWithoutMaintenancePermission_throwsPermissionNotAllowed() {
        // Arrange
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );

        MinorCreditorAccountResponse currentAccount =
            currentMinorCreditorAccount(true);

        PatchMinorCreditorAccountRequest request =
            creditorDetailsPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext())
            .thenReturn(userState);

        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentAccount);

        // Act
        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(
                1L,
                request,
                BigInteger.ONE,
                "10"
            )
        );

        // Assert
        assertThat(exception.getPermission())
            .containsExactly(
                FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR
            );

        assertThat(exception.getBusinessUnitId())
            .isEqualTo((short) 10);

        verify(minorCreditorSearchProxy, never())
            .updateMinorCreditorAccount(
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            );
    }

    @Test
    void updateMinorCreditorAccount_paymentHoldOnly_isAllowedWithHoldPermission() {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(false);
        currentAccount.getPayment().setAccountName(null);
        final PatchMinorCreditorAccountRequest request = holdOnlyPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        )).thenReturn(currentAccount);

        minorCreditorService.updateMinorCreditorAccount(
            1L,
            request,
            BigInteger.ONE,
            "10"
        );

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        );
    }

    @Test
    void updateMinorCreditorAccount_holdObjectRequiresHoldPermissionEvenWhenValueIsUnchanged() {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR
        );
        PatchMinorCreditorAccountRequest request = holdOnlyPatchRequest(false);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));

        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10")
        );

        assertThat(exception.getPermission())
            .containsExactly(FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any()
        );
    }

    @Test
    void updateMinorCreditorAccount_holdAndAddressSectionsRequireMaintenancePermission() {
        assertHoldPermissionCannotUpdate(new PatchMinorCreditorAccountRequest()
            .address(new AddressDetailsCommon().addressLine1("Updated Street"))
            .paymentHold(new PaymentHoldCommon().holdPayment(true)));
    }

    @Test
    void updateMinorCreditorAccount_holdPermissionCannotUpdatePartyDetails() {
        assertHoldPermissionCannotUpdate(new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("2").organisationFlag(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(true)));
    }

    @Test
    void updateMinorCreditorAccount_holdPermissionCannotUpdatePaymentDetails() {
        assertHoldPermissionCannotUpdate(new PatchMinorCreditorAccountRequest()
            .payByBacs(new PayByBacsCommon().payByBacs(false))
            .paymentHold(new PaymentHoldCommon().holdPayment(true)));
    }

    @Test
    void updateMinorCreditorAccount_holdPermissionCannotUpdateAddressWithoutHoldSection() {
        assertHoldPermissionCannotUpdate(
            new PatchMinorCreditorAccountRequest()
                .address(new AddressDetailsCommon().addressLine1("Updated Street"))
        );
    }

    private void assertHoldPermissionCannotUpdate(PatchMinorCreditorAccountRequest request) {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));

        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10")
        );

        assertThat(exception.getPermission())
            .containsExactly(FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any()
        );
    }

    @Test
    void updateMinorCreditorAccount_holdAndCreditorDetailsChangesWithBothPermissions_updatesAccount() {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(false);
        final PatchMinorCreditorAccountRequest request = creditorDetailsPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        )).thenReturn(currentAccount);

        minorCreditorService.updateMinorCreditorAccount(
            1L,
            request,
            BigInteger.ONE,
            "10"
        );

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        );
    }

    @Test
    void updateMinorCreditorAccount_viewCreditorBacsPermissionNotRequired() {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(true);
        final PatchMinorCreditorAccountRequest request = creditorDetailsPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        )).thenReturn(currentAccount);

        minorCreditorService.updateMinorCreditorAccount(
            1L,
            request,
            BigInteger.ONE,
            "10"
        );

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(
            eq(1L), any(), eq(BigInteger.ONE), any(), any(), eq((short) 10)
        );
    }

    @Test
    void updateMinorCreditorAccount_holdOnlyWithoutAnyRequiredPermission_throwsPermissionNotAllowed() {
        UserState userState = mock(UserState.class);
        when(userState.hasBusinessUnitUserWithPermission(
            (short) 10, FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        )).thenReturn(false);
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(false);
        PatchMinorCreditorAccountRequest request = holdOnlyPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);

        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(
                1L,
                request,
                BigInteger.ONE,
                "10"
            )
        );

        assertThat(exception.getPermission())
            .containsExactly(FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        assertThat(exception.getBusinessUnitId()).isEqualTo((short) 10);

        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any()
        );
    }

    @Test
    void updateMinorCreditorAccount_permissionInDifferentBusinessUnit_throwsPermissionNotAllowed() {
        UserState userState = UserStateUtil.permissionUser(
            (short) 10,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD
        );
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(false);
        currentAccount.setBusinessUnitId((short) 20);
        PatchMinorCreditorAccountRequest request = holdOnlyPatchRequest(true);

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);

        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(
                1L,
                request,
                BigInteger.ONE,
                "20"
            )
        );

        assertThat(exception.getPermission())
            .containsExactly(FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        assertThat(exception.getBusinessUnitId()).isEqualTo((short) 20);

        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any()
        );
    }

    private MinorCreditorAccountResponse currentMinorCreditorAccount(boolean holdPayment) {
        MinorCreditorAccountResponse response = new MinorCreditorAccountResponse();
        response.setCreditorAccountId(1L);
        response.setBusinessUnitId((short) 10);
        response.setPartyDetails(
            new PartyDetailsCommon()
                .partyId("1")
                .organisationFlag(true)
        );
        response.setAddress(
            new AddressDetailsCommon()
                .addressLine1("1 Existing Street")
                .postcode("AA1 1AA")
        );
        response.setPayment(
            new MinorCreditorAccountResponseMinorCreditorPayment()
                .payByBacs(true)
                .holdPayment(holdPayment)
                .accountName("Account Name")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("PAY-REF")
        );
        return response;
    }

    private PatchMinorCreditorAccountRequest holdOnlyPatchRequest(boolean holdPayment) {
        return new PatchMinorCreditorAccountRequest()
            .paymentHold(new PaymentHoldCommon().holdPayment(holdPayment));
    }

    private PatchMinorCreditorAccountRequest creditorDetailsPatchRequest(boolean holdPayment) {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(
                new PartyDetailsCommon()
                    .partyId("1")
                    .organisationFlag(true)
            )
            .address(
                new AddressDetailsCommon()
                    .addressLine1("2 Updated Street")
                    .postcode("AA1 1AA")
            )
            .payment(
                new CreditorAccountPaymentDetailsCommon()
                    .accountName("Account Name")
                    .sortCode("112233")
                    .accountNumber("12345678")
                    .accountReference("PAY-REF")
            )
            .payByBacs(new PayByBacsCommon().payByBacs(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(holdPayment));
    }

    @Test
    void updateMinorCreditorAccount_paymentOmitted_acceptsPartyAddressAndHoldUpdate() {
        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR,
            FinesPermission.ADD_AND_REMOVE_PAYMENT_HOLD);
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(true))
            .address(new AddressDetailsCommon())
            .paymentHold(new PaymentHoldCommon().holdPayment(true));

        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10))).thenReturn(new MinorCreditorAccountResponse());

        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10));
    }

    private PatchMinorCreditorAccountRequest validPatchRequest() {
        return new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(true))
            .address(new AddressDetailsCommon())
            .payment(new CreditorAccountPaymentDetailsCommon()
                         .accountName("Account Name")
                         .sortCode("112233")
                         .accountNumber("12345678")
                         .accountReference("PAY-REF"))
            .payByBacs(new PayByBacsCommon().payByBacs(true))
            .paymentHold(new PaymentHoldCommon().holdPayment(true));
    }

    private MinorCreditorAccountResponse responseWithBacsDetails() {
        MinorCreditorAccountResponse response = new MinorCreditorAccountResponse();
        response.setCreditorAccountId(123L);
        response.setBusinessUnitId((short) 10);
        response.setPayment(new MinorCreditorAccountResponseMinorCreditorPayment()
            .accountName("Test Name")
            .sortCode("123456")
            .accountNumber("12345678")
            .accountReference("REF123")
            .payByBacs(true)
            .holdPayment(false));
        return response;
    }

    @Test
    void updateMinorCreditorAccount_emptyRequest_throwsIllegalArgumentException() {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(
                1L, new PatchMinorCreditorAccountRequest(), BigInteger.ONE, "10")
        );
        assertEquals("At least one update section must be provided", exception.getMessage());
        verifyNoInteractions(userStateService, minorCreditorSearchProxy);
    }

    @Test
    void updateMinorCreditorAccount_nullRequest_throwsIllegalArgumentException() {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, null, BigInteger.ONE, "10")
        );
        assertEquals("At least one update section must be provided", exception.getMessage());
        verifyNoInteractions(userStateService, minorCreditorSearchProxy);
    }

    @Test
    void updateMinorCreditorAccount_paymentOnly_isAllowedWithMaintenancePermission() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .payment(new CreditorAccountPaymentDetailsCommon()
                .accountName("Account Name")
                .sortCode("112233")
                .accountNumber("12345678")
                .accountReference("PAY-REF"));

        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10))).thenReturn(new MinorCreditorAccountResponse());

        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10));
    }

    @Test
    void updateMinorCreditorAccount_payByBacsOnlyFalse_isAllowedWithMaintenancePermission() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .payByBacs(new PayByBacsCommon().payByBacs(false));

        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));
        when(minorCreditorSearchProxy.updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10))).thenReturn(new MinorCreditorAccountResponse());

        minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10");

        verify(minorCreditorSearchProxy).updateMinorCreditorAccount(eq(1L), eq(request), eq(BigInteger.ONE), any(),
            any(), eq((short) 10));
    }

    @Test
    void updateMinorCreditorAccount_bacsPaymentRequiresNonBlankBankDetails() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .payment(new CreditorAccountPaymentDetailsCommon())
            .payByBacs(new PayByBacsCommon().payByBacs(true));
        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));

        assertThrows(UnprocessableException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10"));
        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateMinorCreditorAccount_enablingBacsRequiresCompleteResultingPaymentDetails() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .payByBacs(new PayByBacsCommon().payByBacs(true));
        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        MinorCreditorAccountResponse currentAccount = currentMinorCreditorAccount(false);
        currentAccount.getPayment().setAccountNumber(null);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L)).thenReturn(currentAccount);

        assertThrows(UnprocessableException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10"));

        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateMinorCreditorAccount_clearingBankDetailsWhileBacsRemainsEnabled_isRejected() {
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .payment(new CreditorAccountPaymentDetailsCommon());
        UserState userState = UserStateUtil.permissionUser((short) 10,
            FinesPermission.ACCOUNT_MAINTENANCE_MINOR_CREDITOR);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);
        when(minorCreditorSearchProxy.getMinorCreditorAccount(1L))
            .thenReturn(currentMinorCreditorAccount(false));

        assertThrows(UnprocessableException.class,
            () -> minorCreditorService.updateMinorCreditorAccount(1L, request, BigInteger.ONE, "10"));

        verify(minorCreditorSearchProxy, never()).updateMinorCreditorAccount(
            any(), any(), any(), any(), any(), any());
    }

}
