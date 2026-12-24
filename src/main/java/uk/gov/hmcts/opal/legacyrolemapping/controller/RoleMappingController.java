package uk.gov.hmcts.opal.legacyrolemapping.controller;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.generated.http.api.RoleMappingApi;
import uk.gov.hmcts.opal.generated.model.RoleMappingUploadResult;
import uk.gov.hmcts.opal.generated.model.RoleMappingUser;
import uk.gov.hmcts.opal.legacyrolemapping.dto.MappingFileProcessingResultDto;
import uk.gov.hmcts.opal.legacyrolemapping.service.UserRoleUploadService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@RestController
@Slf4j(topic = "opal.RoleMappingController")
@RequiredArgsConstructor
@SecurityScheme(name = "RoleMappingAuthentication", type = SecuritySchemeType.HTTP, scheme = "bearer",
    bearerFormat = "JWT")
public class RoleMappingController implements RoleMappingApi {

    private final DynamicConfigService dynamicConfigService;
    private final UserRoleUploadService userRoleUploadService;

    @Override
    @FeatureToggle(feature = RELEASE_1A_1_3, defaultValueProperty = RELEASE_1A_1_3_ENABLED_PROPERTY)
    public ResponseEntity<RoleMappingUploadResult> uploadRoleMapping(MultipartFile file) {
        log.debug(":POST:uploadRoleMapping:");

        if (!dynamicConfigService.isLegacyMode()) {
            throw new FeatureDisabledException("Only accessible in legacy mode");
        }

        if (!SecurityUtil.getOpalJwtAuthenticationTokenForCurrentUser()
            .hasPermission(FinesPermission.ROLE_MAPPING)) {
            throw new PermissionNotAllowedException(FinesPermission.ROLE_MAPPING);
        }

        MappingFileProcessingResultDto result = userRoleUploadService.validateAndUploadRoleMappingCsv(file);
        RoleMappingUploadResult response = new RoleMappingUploadResult()
            .validUsers(result.validUsers().stream()
                .map(user -> new RoleMappingUser()
                    .emailAddress(user.emailAddress())
                    .roleToBusinessUnits(user.roleToBusinessUnits()))
                .toList())
            .invalidEmails(result.invalidEmails());
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(response);
    }

}
