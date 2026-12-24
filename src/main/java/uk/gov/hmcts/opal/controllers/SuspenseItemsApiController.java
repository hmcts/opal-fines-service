package uk.gov.hmcts.opal.controllers;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE_ENABLED_PROPERTY;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.annotation.JsonSchemaValidated;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.generated.http.api.SuspenseItemsApi;
import uk.gov.hmcts.opal.generated.model.RepaySuspenseItemToThirdPartyRequestSuspenseItems;
import uk.gov.hmcts.opal.generated.model.RepaySuspenseItemToThirdPartyResponseSuspenseItems;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.SuspenseRepaymentService;

@RestController
@RequiredArgsConstructor
@Slf4j(topic = "opal.SuspenseItemsApiController")
@SecurityScheme(name = "permissionsSuspenseItems", type = SecuritySchemeType.HTTP, scheme = "bearer",
    bearerFormat = "JWT")
public class SuspenseItemsApiController implements SuspenseItemsApi {

    private final DynamicConfigService dynamicConfigService;
    private final SuspenseRepaymentService suspenseRepaymentService;

    @Override
    @FeatureToggle(feature = RELEASE_1C_SUSPENSE, defaultValueProperty = RELEASE_1C_SUSPENSE_ENABLED_PROPERTY)
    public ResponseEntity<RepaySuspenseItemToThirdPartyResponseSuspenseItems> repaySuspenseItemToThirdParty(
        Long suspenseItemId, Short businessUnitId, String ifMatch,
        @JsonSchemaValidated(schemaPath = "classpath:openapi/SuspenseItems.yaml#/components/schemas/"
            + "RepaySuspenseItemToThirdPartyRequest", sensitiveRequest = true)
        RepaySuspenseItemToThirdPartyRequestSuspenseItems request) {

        if (dynamicConfigService.isLegacyMode()) {
            log.debug("Rejecting third-party suspense repayment in Legacy mode");
            throw new FeatureDisabledException("Third-party suspense repayment is only available in Opal mode");
        }

        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(suspenseRepaymentService.repay(suspenseItemId, businessUnitId, ifMatch, request));
        } catch (DataIntegrityViolationException ex) {
            throw new PersistenceException("Unable to persist the suspense repayment", ex);
        }
    }
}
