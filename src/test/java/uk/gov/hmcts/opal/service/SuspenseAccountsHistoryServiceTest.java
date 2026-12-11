package uk.gov.hmcts.opal.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.MANAGE_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.VIEW_SUSPENSE_ITEMS;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsersV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.generated.model.SuspenseItemHistoryCommonStrict;
import uk.gov.hmcts.opal.service.proxy.SuspenseAccountsHistoryServiceProxy;

@ExtendWith(MockitoExtension.class)
class SuspenseAccountsHistoryServiceTest {

    @Mock
    private UserStateService userStateService;

    @Mock
    private SuspenseAccountsHistoryServiceProxy proxy;

    @InjectMocks
    private SuspenseAccountsHistoryService service;

    @ParameterizedTest
    @EnumSource(value = PermissionV2.class, names = { "VIEW_SUSPENSE_ITEMS", "MANAGE_SUSPENSE_ITEMS" })
    void getHistory_allowsEitherPermission(PermissionV2 permission) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWith(permission));
        SuspenseItemHistoryCommonStrict expected =
            new SuspenseItemHistoryCommonStrict().businessUnitId(123).suspenseItemId(1L);
        when(proxy.getSuspenseItemHistory((short) 123, 12345L)).thenReturn(expected);

        SuspenseItemHistoryCommonStrict result = service.getSuspenseItemHistory((short) 123, 12345L);

        assertEquals(expected, result);
        verify(proxy).getSuspenseItemHistory((short) 123, 12345L);
    }

    @ParameterizedTest
    @EnumSource(value = PermissionV2.class, mode = EnumSource.Mode.EXCLUDE,
        names = { "VIEW_SUSPENSE_ITEMS", "MANAGE_SUSPENSE_ITEMS" })
    void getHistory_rejectsUnrelatedPermission(PermissionV2 permission) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWith(permission));

        assertAccessDenied();
    }

    @Test
    void getHistory_rejectsUserWithoutBusinessUnits() {
        UserStateV2 user = UserStateV2.builder().userId(1L).username("test-user")
            .domains(Map.of(Domain.FINES, DomainBusinessUnitUsersV2
                .builder()
                .businessUnitUsers(List.of(BusinessUnitUserV2.builder().build()))
                .build()))
            .build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(user);

        assertAccessDenied();
    }

    private void assertAccessDenied() {
        PermissionNotAllowedException exception = assertThrows(PermissionNotAllowedException.class,
            () -> service.getSuspenseItemHistory((short) 123, 12345L));

        assertArrayEquals(new PermissionV2[] { VIEW_SUSPENSE_ITEMS, MANAGE_SUSPENSE_ITEMS },
            exception.getPermission());
        verifyNoInteractions(proxy);
    }

    private UserStateV2 userWith(PermissionV2 permission) {
        BusinessUnitUserV2 businessUnitUser = BusinessUnitUserV2.builder()
            .businessUnitId((short) 123)
            .permissions(Set.of(permission))
            .build();

        return UserStateV2.builder()
            .userId(1L)
            .username("test-user")
            .domains(Map.of(Domain.FINES, DomainBusinessUnitUsersV2
                    .builder()
                    .businessUnitUsers(List.of(businessUnitUser))
                    .build()))
            .build();
    }
}
