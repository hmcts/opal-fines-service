package uk.gov.hmcts.opal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.controllers.util.UserStateUtil.allPermissionsUser;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openapitools.jackson.nullable.JsonNullable;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsersV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.controllers.util.UserStateUtil;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.dto.DefendantAccountSummaryDto;
import uk.gov.hmcts.opal.dto.EnforcementStatus;
import uk.gov.hmcts.opal.dto.GetDefendantAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.dto.GetDefendantAccountConsolidatedAccountsResult;
import uk.gov.hmcts.opal.dto.history.DefendantAccountHistoryResponse;
import uk.gov.hmcts.opal.dto.search.AccountSearchDto;
import uk.gov.hmcts.opal.dto.search.DefendantAccountSearchResultsDto;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.exception.RequiredPermissionException;
import uk.gov.hmcts.opal.exception.UnprocessableException;
import uk.gov.hmcts.opal.generated.model.ConsolidatedAccountDefendantAccount;
import uk.gov.hmcts.opal.generated.model.DefendantAccountSearchReferenceNumberDefendantAccount;
import uk.gov.hmcts.opal.generated.model.GetDefendantAccountHeaderSummary200Response;
import uk.gov.hmcts.opal.generated.model.MasterAccountDefendantAccount;
import uk.gov.hmcts.opal.generated.model.PostDefendantAccountSearchRequestDefendantAccount;
import uk.gov.hmcts.opal.generated.model.PostDefendantAccountSearchResponseDefendantAccount;
import uk.gov.hmcts.opal.generated.model.UpdateDefendantAccountRequestPayload;
import uk.gov.hmcts.opal.mapper.request.DefendantAccountSearchRequestMapper;
import uk.gov.hmcts.opal.mapper.response.DefendantAccountSearchResponseMapper;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.service.opal.ConsolidatedAccountPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.DefendantAccountHistoryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.DefendantAccountSearchPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.DefendantAccountSummaryPdplLoggingService;
import uk.gov.hmcts.opal.service.opal.OpalDefendantAccountService;
import uk.gov.hmcts.opal.service.proxy.DefendantAccountServiceProxy;

@ExtendWith(MockitoExtension.class)
class DefendantAccountServiceTest {

    @Mock
    private DefendantAccountServiceProxy defendantAccountServiceProxy;

    @Mock
    private UserStateService userStateService;

    @Mock
    private UserStateV2 userState;

    @Mock
    private UserStateV2 userStateV2;

    @Mock
    private DomainBusinessUnitUsersV2 domainBusinessUnitUsers;

    @Mock
    private DefendantAccountRepository defendantAccountRepository;

    @Mock
    private OpalDefendantAccountService opalDefendantAccountService;

    @Mock
    private DefendantAccountSearchRequestMapper defendantAccountSearchRequestMapper;

    @Mock
    private DefendantAccountSearchResponseMapper defendantAccountSearchResponseMapper;

    @Mock
    private DefendantAccountSearchRequestValidator defendantAccountSearchRequestValidator;

    @Mock
    private DefendantAccountHistoryPdplLoggingService defendantAccountHistoryPdplLoggingService;

    @Mock
    private DefendantAccountSearchPdplLoggingService defendantAccountSearchPdplLoggingService;

    @Mock
    private DefendantAccountSummaryPdplLoggingService defendantAccountSummaryPdplLoggingService;

    @Mock
    private ConsolidatedAccountPdplLoggingService consolidatedAccountPdplLoggingService;

    @InjectMocks
    private DefendantAccountService defendantAccountService;

    @Test
    void testGetHeaderSummary() {
        // Arrange
        GetDefendantAccountHeaderSummary200Response response = GetDefendantAccountHeaderSummary200Response.builder()
            .accountNumber("X123")
            .hasConsolidatedAccounts(Boolean.FALSE)
            .build();
        DefendantAccountHeaderSummary headerSummary = DefendantAccountHeaderSummary.builder()
            .version(BigInteger.ZERO)
            .response(response)
            .build();

        when(defendantAccountServiceProxy.getHeaderSummary(anyLong())).thenReturn(headerSummary);

        UserStateV2 user = UserStateUtil.allFinesPermissionUser();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(user);
        // Act
        DefendantAccountHeaderSummary result = defendantAccountService.getHeaderSummary(1L);

        // Assert
        assertNotNull(result);
        assertEquals("X123", result.getResponse().getAccountNumber());
        assertFalse(result.getResponse().getHasConsolidatedAccounts());
        verify(defendantAccountSummaryPdplLoggingService).logHeaderSummary(headerSummary, user.getUserId());
    }

    @Test
    void testGetHeaderSummary_forbiddenWhenUserHasNoPermission() {
        // Arrange
        UserStateV2 user = UserStateUtil.noPermissionsUser();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(user);

        // Act & Assert
        PermissionNotAllowedException ex = assertThrows(
            PermissionNotAllowedException.class,
            () -> defendantAccountService.getHeaderSummary(1L)
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
    }

    @Test
    void testGetHeaderSummary_happyPath_proxyCalled() {
        UserStateV2 userWithPerm = UserStateUtil.permissionUser(
            (short) 77, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        GetDefendantAccountHeaderSummary200Response response = GetDefendantAccountHeaderSummary200Response.builder()
            .accountNumber("X123")
            .hasConsolidatedAccounts(Boolean.TRUE)
            .build();
        DefendantAccountHeaderSummary expected = DefendantAccountHeaderSummary.builder()
            .version(BigInteger.ZERO)
            .response(response)
            .build();

        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWithPerm);
        when(defendantAccountServiceProxy.getHeaderSummary(anyLong())).thenReturn(expected);

        DefendantAccountHeaderSummary result = defendantAccountService.getHeaderSummary(1L);

        assertNotNull(result);
        assertEquals("X123", result.getResponse().getAccountNumber());
        assertTrue(result.getResponse().getHasConsolidatedAccounts());
        verify(defendantAccountServiceProxy).getHeaderSummary(1L);
        verify(defendantAccountSummaryPdplLoggingService).logHeaderSummary(expected, userWithPerm.getUserId());
    }

    @Test
    void testSearchDefendantAccounts_forbiddenWhenUserHasNoPermission() {

        //Arrange
        UserStateV2 user = UserStateUtil.noPermissionsUser();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(user);

        AccountSearchDto dto = AccountSearchDto.builder().build();

        // Act & Assert
        PermissionNotAllowedException ex = assertThrows(
            PermissionNotAllowedException.class,
            () -> defendantAccountService.searchDefendantAccounts(dto)
        );

        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(defendantAccountServiceProxy, defendantAccountSearchPdplLoggingService);
    }

    @Test
    void testSearchDefendantAccounts_happyPath_proxyCalled() {
        UserStateV2 userWithPerm = UserStateUtil.permissionUser(
            (short) 77, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        DefendantAccountSearchResultsDto expected = DefendantAccountSearchResultsDto.builder().build();

        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWithPerm);
        when(defendantAccountServiceProxy.searchDefendantAccounts(any(AccountSearchDto.class))).thenReturn(expected);

        AccountSearchDto dto = AccountSearchDto.builder().build();
        DefendantAccountSearchResultsDto result = defendantAccountService.searchDefendantAccounts(dto);

        assertNotNull(result);
        verify(defendantAccountServiceProxy).searchDefendantAccounts(dto);
        verify(defendantAccountSearchPdplLoggingService).logSearchResults(userWithPerm, expected, false);
    }

    @Test
    void getHistory_whenUserHasPermission_logsAndReturnsProxyResponse_happyPath() {
        UserStateV2 permittedUser = allPermissionsUser();
        DefendantAccountHistoryResponse expectedResponse = DefendantAccountHistoryResponse.builder()
            .historyItems(List.of())
            .build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(permittedUser);
        when(defendantAccountServiceProxy.getHistory(anyLong(), any())).thenReturn(expectedResponse);

        DefendantAccountHistoryResponse result = defendantAccountService.getHistory(77L, null, null, List.of());

        assertSame(expectedResponse, result);
        verify(defendantAccountHistoryPdplLoggingService).logHistoryItems(permittedUser, expectedResponse);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {false, true})
    void searchDefendantAccounts_validatesThenLogsBeforeMapping(Boolean consolidationSearch) {
        PostDefendantAccountSearchRequestDefendantAccount request =
            PostDefendantAccountSearchRequestDefendantAccount.builder()
                .activeAccountsOnly(true)
                .consolidationSearch(consolidationSearch)
                .businessUnitIds(List.of((short) 77))
                .referenceNumber(new DefendantAccountSearchReferenceNumberDefendantAccount()
                    .organisation(false)
                    .accountNumber("A123"))
                .build();
        AccountSearchDto mappedRequest = AccountSearchDto.builder().consolidationSearch(consolidationSearch).build();
        DefendantAccountSearchResultsDto proxyResults = DefendantAccountSearchResultsDto.builder().build();
        PostDefendantAccountSearchResponseDefendantAccount expectedResponse =
            PostDefendantAccountSearchResponseDefendantAccount.builder()
                .count(0)
                .defendantAccounts(List.of())
                .build();

        when(defendantAccountSearchRequestMapper.toAccountSearchDto(request)).thenReturn(mappedRequest);
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(true);
        when(defendantAccountServiceProxy.searchDefendantAccounts(mappedRequest)).thenReturn(proxyResults);
        when(defendantAccountSearchResponseMapper.toResponse(proxyResults)).thenReturn(expectedResponse);

        PostDefendantAccountSearchResponseDefendantAccount result =
            defendantAccountService.searchDefendantAccounts(request);

        assertSame(expectedResponse, result);
        InOrder order = inOrder(defendantAccountSearchRequestValidator, defendantAccountSearchRequestMapper,
            defendantAccountServiceProxy, defendantAccountSearchPdplLoggingService,
            defendantAccountSearchResponseMapper);
        order.verify(defendantAccountSearchRequestValidator).validateAndCheckFeature(request);
        order.verify(defendantAccountSearchRequestMapper).toAccountSearchDto(request);
        order.verify(defendantAccountServiceProxy).searchDefendantAccounts(mappedRequest);
        order.verify(defendantAccountSearchPdplLoggingService)
            .logSearchResults(userState, proxyResults, Boolean.TRUE.equals(consolidationSearch));
        order.verify(defendantAccountSearchResponseMapper).toResponse(proxyResults);
    }

    @Test
    void searchDefendantAccounts_disabledFeaturePreventsSearchAndLogging() {
        PostDefendantAccountSearchRequestDefendantAccount request =
            PostDefendantAccountSearchRequestDefendantAccount.builder().consolidationSearch(true).build();
        FeatureDisabledException failure = new FeatureDisabledException("Consolidation disabled");
        doThrow(failure).when(defendantAccountSearchRequestValidator).validateAndCheckFeature(request);

        assertSame(failure, assertThrows(FeatureDisabledException.class,
            () -> defendantAccountService.searchDefendantAccounts(request)));

        verifyNoInteractions(defendantAccountSearchRequestMapper, defendantAccountServiceProxy,
            defendantAccountSearchPdplLoggingService, defendantAccountSearchResponseMapper);
    }

    @Test
    void searchDefendantAccounts_loggingFailurePreventsResponseMapping() {
        PostDefendantAccountSearchRequestDefendantAccount request =
            PostDefendantAccountSearchRequestDefendantAccount.builder().consolidationSearch(true).build();
        AccountSearchDto mappedRequest = AccountSearchDto.builder().consolidationSearch(true).build();
        DefendantAccountSearchResultsDto results = DefendantAccountSearchResultsDto.builder()
            .defendantAccounts(List.of(DefendantAccountSummaryDto.builder()
                .defendantAccountId("77").organisation(false).build())).build();
        UserStateV2 permittedUser = allPermissionsUser();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(permittedUser);
        when(defendantAccountSearchRequestMapper.toAccountSearchDto(request)).thenReturn(mappedRequest);
        when(defendantAccountServiceProxy.searchDefendantAccounts(mappedRequest)).thenReturn(results);
        PdplLoggingException failure = new PdplLoggingException("Queue unavailable");
        doThrow(failure).when(defendantAccountSearchPdplLoggingService)
            .logSearchResults(permittedUser, results, true);

        assertSame(failure, assertThrows(PdplLoggingException.class,
            () -> defendantAccountService.searchDefendantAccounts(request)));

        verifyNoInteractions(defendantAccountSearchResponseMapper);
    }

    @Test
    void searchDefendantAccounts_failedSearchDoesNotLogOrMapResults() {
        PostDefendantAccountSearchRequestDefendantAccount request =
            PostDefendantAccountSearchRequestDefendantAccount.builder().consolidationSearch(true).build();
        AccountSearchDto mappedRequest = AccountSearchDto.builder().consolidationSearch(true).build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(allPermissionsUser());
        when(defendantAccountSearchRequestMapper.toAccountSearchDto(request)).thenReturn(mappedRequest);
        UnprocessableException failure = new UnprocessableException("Too many results");
        when(defendantAccountServiceProxy.searchDefendantAccounts(mappedRequest)).thenThrow(failure);

        assertSame(failure, assertThrows(UnprocessableException.class,
            () -> defendantAccountService.searchDefendantAccounts(request)));

        verifyNoInteractions(defendantAccountSearchPdplLoggingService, defendantAccountSearchResponseMapper);
    }

    @Test
    void getAtAGlance_whenUserHasPermission_returnsProxyResult() {
        // arrange
        Long defendantAccountId = 77L;
        GetDefendantAccountAtAGlanceResponse proxyResponse = new GetDefendantAccountAtAGlanceResponse();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(true);
        when(userState.getUserId()).thenReturn(789L);
        when(defendantAccountServiceProxy.getAtAGlance(defendantAccountId)).thenReturn(proxyResponse);

        // act
        GetDefendantAccountAtAGlanceResponse result =
            defendantAccountService.getAtAGlance(defendantAccountId);

        // assert
        assertSame(proxyResponse, result, "Should return exactly the proxy response");

        // verify interactions
        verify(userStateService).getUserStateFromSecurityContext();
        verify(userState).anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verify(defendantAccountServiceProxy).getAtAGlance(defendantAccountId);
        verify(defendantAccountSummaryPdplLoggingService).logAtAGlance(proxyResponse, 789L);
        verifyNoMoreInteractions(userStateService, userState, defendantAccountServiceProxy,
            defendantAccountSummaryPdplLoggingService);
    }

    @Test
    void getAtAGlance_whenUserLacksPermission_throwsPermissionNotAllowed() {
        // arrange
        Long defendantAccountId = 77L;
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);

        // act + assert
        PermissionNotAllowedException ex = assertThrows(
            PermissionNotAllowedException.class,
            () -> defendantAccountService.getAtAGlance(defendantAccountId)
        );
        assertTrue(
            ex.getMessage() == null || ex.getMessage().contains(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS.name()),
            "Exception should mention the denied permission"
        );
        assertThat(ex.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        // proxy must not be called
        verify(userStateService).getUserStateFromSecurityContext();
        verify(userState).anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(defendantAccountServiceProxy);
        verifyNoMoreInteractions(userStateService, userState);
    }


    @Test
    void getConsolidatedAccounts_whenUserHasSearchAndViewPermission_returnsProxyResult() {
        Long defendantAccountId = 77L;
        GetDefendantAccountConsolidatedAccountsResult proxyResponse =
            GetDefendantAccountConsolidatedAccountsResult.builder()
                .version(BigInteger.ONE)
                .build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(true);
        when(defendantAccountServiceProxy.getConsolidatedAccounts(defendantAccountId)).thenReturn(proxyResponse);

        GetDefendantAccountConsolidatedAccountsResult result =
            defendantAccountService.getConsolidatedAccounts(defendantAccountId);

        assertSame(proxyResponse, result);
        verify(userStateService).getUserStateFromSecurityContext();
        verify(userState).anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verify(defendantAccountServiceProxy).getConsolidatedAccounts(defendantAccountId);
        verifyNoMoreInteractions(userStateService, userState, defendantAccountServiceProxy);
    }

    @Test
    void getConsolidatedAccounts_whenLoggingFails_propagatesFailure() {
        GetDefendantAccountConsolidatedAccountsResult response =
            GetDefendantAccountConsolidatedAccountsResult.builder()
                .payload(List.of(ConsolidatedAccountDefendantAccount.builder().accountId(101L).build()))
                .build();
        givenConsolidatedAccountsResponse(response);
        RuntimeException failure = new RuntimeException("queue unavailable");
        doThrow(failure).when(consolidatedAccountPdplLoggingService)
            .logIndividualChildAccounts(userState, response);

        assertThrows(RuntimeException.class, () -> defendantAccountService.getConsolidatedAccounts(77L));
    }

    @Test
    void getConsolidatedAccounts_whenUserLacksSearchAndViewPermission_throwsPermissionNotAllowed() {
        Long defendantAccountId = 77L;
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(false);

        RequiredPermissionException exception = assertThrows(
            RequiredPermissionException.class,
            () -> defendantAccountService.getConsolidatedAccounts(defendantAccountId)
        );

        assertTrue(
            exception.getMessage() == null
                || exception.getMessage().contains(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS.getPermissionName()),
            "Exception should mention the denied permission"
        );
        verify(userStateService).getUserStateFromSecurityContext();
        verify(userState).anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(defendantAccountServiceProxy);
    }


    @Test
    void testGetEnforcementStatus() {
        // Arrange
        EnforcementStatus status = EnforcementStatus.builder()
            .employerFlag(true)
            .isHmrcCheckEligible(true)
            .version(new BigInteger("1234567890123345678901234567890"))
            .build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(allPermissionsUser());
        when(defendantAccountServiceProxy.getEnforcementStatus(anyLong())).thenReturn(status);

        // Act
        EnforcementStatus response = defendantAccountService
            .getEnforcementStatus(33L);

        // Assert
        assertNotNull(response);
        assertTrue(response.getEmployerFlag());
        assertTrue(response.getIsHmrcCheckEligible());
        assertEquals(new BigInteger("1234567890123345678901234567890"), response.getVersion());

    }

    @Test
    void updateDefendantAccount_throwsWhenNoUpdateGroupsProvided() {
        // Arrange
        Long id = 1L;
        UpdateDefendantAccountRequestPayload req = UpdateDefendantAccountRequestPayload.builder().build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(allPermissionsUser());

        // Act
        final String buHeader = "10";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
            defendantAccountService.updateDefendantAccount(id, buHeader, req, "1")
        );

        // Assert
        assertTrue(ex.getMessage().contains("Exactly one update group must be provided"));
        verifyNoInteractions(opalDefendantAccountService);
    }

    @Test
    void getMasterDefendantAccount_whenUserHasPermission_returnsMasterAccountId() {
        Long defendantAccountId = 77L;
        Long masterDefendantAccountId = 42L;

        givenMasterAccountUserHasPermission(true);
        when(defendantAccountRepository.findMasterDefendantAccountId(defendantAccountId))
            .thenReturn(masterDefendantAccountId);
        MasterAccountDefendantAccount result = defendantAccountService.getMasterDefendantAccount(defendantAccountId);

        assertEquals(JsonNullable.of(masterDefendantAccountId), result.getDefendantAccountId());
        verify(defendantAccountRepository).findMasterDefendantAccountId(defendantAccountId);
    }

    @Test
    void getMasterDefendantAccount_whenUserLacksPermission_throwsPermissionNotAllowed() {
        Long defendantAccountId = 77L;
        givenMasterAccountUserHasPermission(false);

        PermissionNotAllowedException exception = assertThrows(
            PermissionNotAllowedException.class,
            () -> defendantAccountService.getMasterDefendantAccount(defendantAccountId)
        );

        assertThat(exception.getPermission()).containsExactly(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
        verifyNoInteractions(defendantAccountRepository);
    }

    @Test
    void getMasterDefendantAccount_whenFunctionReturnsNull_throwsEntityNotFound() {
        Long defendantAccountId = 77L;
        givenMasterAccountUserHasPermission(true);
        when(defendantAccountRepository.findMasterDefendantAccountId(defendantAccountId)).thenReturn(null);

        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> defendantAccountService.getMasterDefendantAccount(defendantAccountId)
        );

        assertThat(exception).hasMessage("Defendant Account not found for id: 77");
        verify(defendantAccountRepository).findMasterDefendantAccountId(defendantAccountId);
        verifyNoMoreInteractions(defendantAccountRepository);
    }

    private void givenMasterAccountUserHasPermission(boolean hasPermission) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userStateV2);
        when(userStateV2.getDomainBusinessUnitUsers(Domain.FINES)).thenReturn(domainBusinessUnitUsers);
        when(domainBusinessUnitUsers.anyBusinessUnitUserHasPermission(
            FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(hasPermission);
    }

    private void givenConsolidatedAccountsResponse(GetDefendantAccountConsolidatedAccountsResult response) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.anyBusinessUnitUserHasPermission(FinesPermission.SEARCH_AND_VIEW_ACCOUNTS)).thenReturn(true);
        when(defendantAccountServiceProxy.getConsolidatedAccounts(77L)).thenReturn(response);
    }

}
