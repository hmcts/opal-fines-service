package uk.gov.hmcts.opal.service.opal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsers;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.WriteOffCommand;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountRepositoryService;
import uk.gov.hmcts.opal.service.persistence.WriteOffProcedureRepository;

@ExtendWith(MockitoExtension.class)
class DefendantAccountWriteOffServiceTest {

    private static final long ACCOUNT_ID = 81L;
    private static final short OWNING_BU = 14;
    private static final WriteOffCommand COMMAND = new WriteOffCommand(7L, "ADMIN", "JCAM-A",
        "Synthetic write-off", List.of());

    @Mock
    private DefendantAccountRepositoryService accountRepository;
    @Mock
    private UserStateService userStateService;
    @Mock
    private WriteOffProcedureRepository procedureRepository;
    @InjectMocks
    private DefendantAccountWriteOffService service;

    @BeforeEach
    void setUpAccount() {
        var account = DefendantAccountEntity.builder()
            .businessUnit(BusinessUnitEntity.builder().businessUnitId(OWNING_BU).build())
            .build();
        when(accountRepository.findByDefendantAccountId(ACCOUNT_ID)).thenReturn(Optional.of(account));
    }

    @Test
    void wrongBusinessUnitGrantNeverCallsProcedure() {
        useBusinessUnit((short) 15);

        assertThatThrownBy(() -> service.writeOff(ACCOUNT_ID, COMMAND))
            .isInstanceOf(PermissionNotAllowedException.class);
        verifyNoInteractions(procedureRepository);
    }

    @Test
    void passesTrustedPostingIdentityForOwningBusinessUnit() {
        useBusinessUnit(OWNING_BU);
        when(procedureRepository.isReasonInCategory("JCAM-A", "ADMIN")).thenReturn(true);
        when(procedureRepository.createWriteOff(ACCOUNT_ID, OWNING_BU, "synthetic-buu", "Synthetic Actor", COMMAND))
            .thenReturn(92L);

        assertThat(service.writeOff(ACCOUNT_ID, COMMAND)).isEqualTo(92L);
        verify(procedureRepository).createWriteOff(ACCOUNT_ID, OWNING_BU, "synthetic-buu", "Synthetic Actor", COMMAND);
    }

    @Test
    void rejectsReasonOutsideSelectedCategory() {
        useBusinessUnit(OWNING_BU);

        assertThatThrownBy(() -> service.writeOff(ACCOUNT_ID, COMMAND))
            .isInstanceOf(InvalidReferenceValidationException.class);
    }

    private void useBusinessUnit(short businessUnit) {
        var businessUnitUser = new BusinessUnitUser("synthetic-buu", businessUnit,
            Set.of(FinesPermission.WRITE_OFF.toCommonPermission()));
        var userState = UserStateV2.builder()
            .name("Synthetic Actor")
            .username("synthetic-user")
            .domains(Map.of(Domain.FINES, new DomainBusinessUnitUsers(List.of(businessUnitUser))))
            .build();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
    }
}
