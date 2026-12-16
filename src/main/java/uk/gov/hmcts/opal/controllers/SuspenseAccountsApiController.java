package uk.gov.hmcts.opal.controllers;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_SUSPENSE_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.HttpUtil.buildResponse;

import java.math.BigInteger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.dto.VersionedResponse;
import uk.gov.hmcts.opal.generated.http.api.SuspenseAccountsApi;
import uk.gov.hmcts.opal.generated.model.SuspenseItemHistoryCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseItemSummaryCommonStrict;
import uk.gov.hmcts.opal.service.SuspenseAccountsHistoryService;
import uk.gov.hmcts.opal.service.SuspenseAccountsSummaryService;

@RestController
@Slf4j(topic = "opal.SuspenseAccountsApiController")
@RequiredArgsConstructor
public class SuspenseAccountsApiController implements SuspenseAccountsApi {

    private final SuspenseAccountsSummaryService suspenseAccountsSummaryService;
    private final SuspenseAccountsHistoryService suspenseAccountsHistoryService;

    @FeatureToggle(feature = RELEASE_1C_SUSPENSE, defaultValueProperty = RELEASE_1C_SUSPENSE_ENABLED_PROPERTY)
    @Override
    public ResponseEntity<SuspenseItemSummaryCommonStrict> getSuspenseItemSummary(Short businessUnitId,
        Long suspenseItemNumber) {

        log.debug("GET: getSuspenseItemSummary: businessUnitId: {}, suspenseItemNumber: {}",
            businessUnitId, suspenseItemNumber);

        VersionedResponse<SuspenseItemSummaryCommonStrict> response = suspenseAccountsSummaryService
            .getSuspenseAccountsSummary(businessUnitId, BigInteger.valueOf(suspenseItemNumber));

        if (response == null) {
            return buildResponse(SuspenseItemSummaryCommonStrict.builder().build());
        }

        return response.toResponseEntity(HttpStatus.OK);
    }

    @Override
    @FeatureToggle(feature = RELEASE_1C_SUSPENSE, defaultValueProperty = RELEASE_1C_SUSPENSE_ENABLED_PROPERTY)
    public ResponseEntity<SuspenseItemHistoryCommonStrict> getSuspenseItemHistory(Short businessUnitId,
        Long suspenseItemId) {

        log.debug("GET: getSuspenseItemHistory: businessUnitId: {}, suspenseItemId: {}",
            businessUnitId, suspenseItemId);

        SuspenseItemHistoryCommonStrict suspenseItemHistoryCommonStrict =
            suspenseAccountsHistoryService.getSuspenseItemHistory(businessUnitId, suspenseItemId);

        return buildResponse(suspenseItemHistoryCommonStrict, suspenseItemHistoryCommonStrict);
    }

}
