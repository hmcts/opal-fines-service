package uk.gov.hmcts.opal.legacyrolemapping.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.models.BlobStorageException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.spring.security.OpalJwtAuthenticationToken;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsers;
import uk.gov.hmcts.opal.common.user.authorisation.model.Permission;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.controllers.advice.GlobalExceptionHandler;
import uk.gov.hmcts.opal.legacyrolemapping.dto.MappingFileProcessingResultDto;
import uk.gov.hmcts.opal.legacyrolemapping.dto.ParsedUserMappingDto;
import uk.gov.hmcts.opal.legacyrolemapping.service.UserRoleMappingParserService;
import uk.gov.hmcts.opal.legacyrolemapping.service.UserRoleUploadService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@ExtendWith(MockitoExtension.class)
class RoleMappingControllerTest {

    private static final String UPLOAD_PATH = "/users/role-mapping/upload";

    @Mock
    private DynamicConfigService dynamicConfigService;

    @Mock
    private UserRoleUploadService userRoleUploadService;

    @Mock
    private BlobClient blobClient;

    @InjectMocks
    private RoleMappingController controller;

    private final MockMultipartFile file = new MockMultipartFile("file", new byte[0]);

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadRoleMapping_returnsJsonMappingResult() throws Exception {
        authenticateWith(Set.of(new Permission(35L, "Role Mapping")));
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        var user = new ParsedUserMappingDto("first@example.invalid", Map.of("1", Set.of("65")));
        var uploadResult = new MappingFileProcessingResultDto(List.of(user), Set.of());
        when(userRoleUploadService.validateAndUploadRoleMappingCsv(file)).thenReturn(uploadResult);

        mvc(controller).perform(multipart(UPLOAD_PATH).file(file)
                .accept(MediaType.APPLICATION_PROBLEM_JSON, MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.validUsers[0].emailAddress").value("first@example.invalid"))
            .andExpect(jsonPath("$.validUsers[0].roleToBusinessUnits['1'][0]").value("65"))
            .andExpect(jsonPath("$.invalidEmails").isEmpty());

        verify(userRoleUploadService).validateAndUploadRoleMappingCsv(file);
    }

    @Test
    void uploadRoleMapping_rejectsUserWithoutRoleMappingPermission() {
        authenticateWith(Set.of());
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);

        assertThrows(PermissionNotAllowedException.class, () -> controller.uploadRoleMapping(file));

        verifyNoInteractions(userRoleUploadService);
    }

    @Test
    void uploadRoleMapping_returnsNotFoundOutsideLegacyMode() throws Exception {
        authenticateWith(Set.of(new Permission(35L, "Role Mapping")));
        when(dynamicConfigService.isLegacyMode()).thenReturn(false);

        mvc(controller).perform(multipart(UPLOAD_PATH).file(file))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Feature Disabled"));

        verifyNoInteractions(userRoleUploadService);
    }

    @Test
    void uploadRoleMapping_returnsBadRequestWhenFileIsMissing() throws Exception {
        mvc(controller).perform(multipart(UPLOAD_PATH))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Missing Required Part"));
        verifyNoInteractions(userRoleUploadService);
    }

    @Test
    void uploadRoleMapping_rejectsNonMultipartContentType() throws Exception {
        mvc(controller).perform(post(UPLOAD_PATH).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(userRoleUploadService);
    }

    @Test
    void uploadRoleMapping_returnsProblemDetailWhenStorageRejectsWrite() throws Exception {
        authenticateWith(Set.of(new Permission(35L, "Role Mapping")));
        when(dynamicConfigService.isLegacyMode()).thenReturn(true);
        var uploadService = new UserRoleUploadService(blobClient, new UserRoleMappingParserService());
        var uploadController = new RoleMappingController(dynamicConfigService, uploadService);
        var mapping = new MockMultipartFile("file", "role-mapping.csv", "text/csv",
            "email_address,business_unit_id,role_id\nfirst@example.invalid,65,1\n".getBytes(StandardCharsets.UTF_8));
        doThrow(new BlobStorageException("Storage diagnostic", null, null))
            .when(blobClient).upload(any(InputStream.class), eq(mapping.getSize()), eq(true));

        mvc(uploadController).perform(multipart(UPLOAD_PATH).file(mapping))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.detail").value("Failed to store role mapping file"));
    }

    private static MockMvc mvc(RoleMappingController uploadController) {
        return standaloneSetup(uploadController)
            .setControllerAdvice(new GlobalExceptionHandler(), new OpalGlobalExceptionHandler())
            .build();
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
