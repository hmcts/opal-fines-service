package uk.gov.hmcts.opal.controllers;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.VersionUtils.createETag;

import java.math.BigInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.generated.http.api.DefendantAccountWriteOffApi;
import uk.gov.hmcts.opal.generated.model.WriteOffImpositionsRequestDefendantAccount;
import uk.gov.hmcts.opal.service.WriteOffRequestValidator;
import uk.gov.hmcts.opal.service.opal.DefendantAccountWriteOffService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;

@RestController
@RequiredArgsConstructor
public class DefendantAccountWriteOffApiController implements DefendantAccountWriteOffApi {

    private final DefendantAccountWriteOffService writeOffService;
    private final WriteOffRequestValidator requestValidator;
    private final DynamicConfigService dynamicConfigService;

    @Override
    @FeatureToggle(feature = RELEASE_1C_WRITE_OFF, defaultValueProperty = RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY)
    public ResponseEntity<Void> writeOffImpositions(
        Long id, String ifMatch, WriteOffImpositionsRequestDefendantAccount request
    ) {
        if (dynamicConfigService.isLegacyMode()) {
            throw new FeatureDisabledException("Imposition write-off is only available in Opal mode.");
        }

        long version = writeOffService.writeOff(id, requestValidator.validate(ifMatch, request));
        return ResponseEntity.noContent().eTag(createETag(() -> BigInteger.valueOf(version))).build();
    }
}
