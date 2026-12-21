package uk.gov.hmcts.opal.legacyrolemapping.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.OK;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import uk.gov.hmcts.opal.common.spring.security.OpalJwtAuthenticationToken;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsers;
import uk.gov.hmcts.opal.common.user.authorisation.model.Permission;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.legacyrolemapping.dto.MappingFileProcessingResultDto;
import uk.gov.hmcts.opal.legacyrolemapping.service.UserRoleUploadService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@ExtendWith(MockitoExtension.class)
class RoleMappingControllerTest {

    @Mock
    private DynamicConfigService dynamicConfigService;

    @Mock
    private UserRoleUploadService userRoleUploadService;

    @InjectMocks
    private RoleMappingController controller;

    private final MockMultipartFile file = new MockMultipartFile("file", new byte[0]);

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadRoleMapping_acceptsRoleMappingPermission() {
        authenticateWith(Set.of(new Permission(35L, "Role Mapping")));
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        var uploadResult = new MappingFileProcessingResultDto(List.of(), Set.of());
        when(userRoleUploadService.validateAndUploadRoleMappingCsv(file)).thenReturn(uploadResult);

        var response = controller.uploadRoleMapping(file);

        assertEquals(OK, response.getStatusCode());
        assertEquals(uploadResult, response.getBody());
        verify(userRoleUploadService).validateAndUploadRoleMappingCsv(file);
    }

    @Test
    void uploadRoleMapping_rejectsUserWithoutRoleMappingPermission() {
        authenticateWith(Set.of());
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);

        assertThrows(PermissionNotAllowedException.class, () -> controller.uploadRoleMapping(file));

        verifyNoInteractions(userRoleUploadService);
    }

    private void authenticateWith(Set<Permission> permissions) {
        var businessUnitUser = BusinessUnitUser.builder()
            .businessUnitId((short) 65)
            .businessUnitUserId("T065AA")
            .permissions(permissions)
            .build();
        var finesDomain = DomainBusinessUnitUsers.builder().businessUnitUsers(List.of(businessUnitUser)).build();
        var userState = UserStateV2.builder()
            .userId(1L)
            .username("test-user")
            .domains(Map.of(Domain.FINES, finesDomain))
            .build();
        var jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("test-user").build();

        SecurityContextHolder.getContext()
            .setAuthentication(new OpalJwtAuthenticationToken(userState, Domain.FINES, jwt, List.of(), null));
    }
}
