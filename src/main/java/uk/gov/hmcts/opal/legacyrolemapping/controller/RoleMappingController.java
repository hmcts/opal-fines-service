package uk.gov.hmcts.opal.legacyrolemapping.controller;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.HttpUtil.buildResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.legacyrolemapping.dto.MappingFileProcessingResultDto;
import uk.gov.hmcts.opal.legacyrolemapping.service.UserRoleUploadService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@RestController
@RequestMapping("/users")
@Slf4j(topic = "opal.RoleMappingController")
@RequiredArgsConstructor
public class RoleMappingController {

    private final DynamicConfigService dynamicConfigService;
    private final UserRoleUploadService userRoleUploadService;

    @PostMapping(value = "role-mapping/upload",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
    @FeatureToggle(feature = RELEASE_1A_1_3, defaultValueProperty = RELEASE_1A_1_3_ENABLED_PROPERTY)
    public ResponseEntity<MappingFileProcessingResultDto> uploadRoleMapping(@RequestPart("file") MultipartFile file) {
        log.debug(":POST:uploadRoleMapping:");

        if (!dynamicConfigService.isLegacyMode()) {
            throw new FeatureDisabledException("Only accessible in legacy mode");
        }

        if (!SecurityUtil.getOpalJwtAuthenticationTokenForCurrentUser()
            .hasPermission(FinesPermission.ROLE_MAPPING.getDescription())) {
            throw new PermissionNotAllowedException(FinesPermission.ROLE_MAPPING);
        }

        return buildResponse(userRoleUploadService.validateAndUploadRoleMappingCsv(file));
    }

}
