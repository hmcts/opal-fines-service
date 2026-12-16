package uk.gov.hmcts.opal.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.MANAGE_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2.VIEW_SUSPENSE_ITEMS;

import java.math.BigInteger;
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
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.VersionedResponse;
import uk.gov.hmcts.opal.generated.model.SuspenseItemSummaryCommonStrict;
import uk.gov.hmcts.opal.service.proxy.SuspenseAccountSummaryServiceProxy;

@ExtendWith(MockitoExtension.class)
class SuspenseAccountsSummaryServiceTest {

    @Mock
    private UserStateService userStateService;

    @Mock
    private SuspenseAccountSummaryServiceProxy proxy;

    @InjectMocks
    private SuspenseAccountsSummaryService service;

    @ParameterizedTest
    @EnumSource(value = PermissionV2.class, names = { "VIEW_SUSPENSE_ITEMS", "MANAGE_SUSPENSE_ITEMS" })
    void getSummary_allowsEitherPermission(PermissionV2 permission) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWith(permission));
        SuspenseItemSummaryCommonStrict expected =
            SuspenseItemSummaryCommonStrict.builder().suspenseItemId(1L).balance("100.0").build();
        when(proxy.getSuspenseAccountsSummary((short) 123, BigInteger.valueOf(12345)))
            .thenReturn(new VersionedResponse<>(expected, 7L));

        VersionedResponse<SuspenseItemSummaryCommonStrict> result = service.getSuspenseAccountsSummary((short) 123,
            BigInteger.valueOf(12345));

        assertEquals(expected, result.getData());
        assertEquals(7L, result.getVersion());
        verify(proxy).getSuspenseAccountsSummary((short) 123, BigInteger.valueOf(12345));
    }

    @ParameterizedTest
    @EnumSource(value = PermissionV2.class, mode = EnumSource.Mode.EXCLUDE,
        names = { "VIEW_SUSPENSE_ITEMS", "MANAGE_SUSPENSE_ITEMS" })
    void getSummary_rejectsUnrelatedPermission(PermissionV2 permission) {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userWith(permission));

        assertAccessDenied();
    }

    @Test
    void getSummary_rejectsUserWithoutBusinessUnits() {
        UserStateV2 user = UserStateV2
            .builder()
            .userId(1L)
            .username("test-user")
            .domains(Map.of(Domain.FINES, DomainBusinessUnitUsersV2
                .builder()
                .businessUnitUsers(List.of())
                .build()))
            .build();

        when(userStateService.getUserStateFromSecurityContext()).thenReturn(user);

        assertAccessDenied();
    }

    private void assertAccessDenied() {
        PermissionNotAllowedException exception = assertThrows(PermissionNotAllowedException.class,
            () -> service.getSuspenseAccountsSummary((short) 123, BigInteger.valueOf(12345)));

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
