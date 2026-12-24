package uk.gov.hmcts.opal.controllers;

import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.HttpUtil.buildResponse;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.generated.http.api.PrisonsApi;
import uk.gov.hmcts.opal.generated.model.PrisonsPrison;
import uk.gov.hmcts.opal.generated.model.PrisonsReferenceDataResponse;
import uk.gov.hmcts.opal.service.legacy.LegacyPrisonService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.PrisonService;

@RestController
@Slf4j(topic = "opal.PrisonsApiController")
public class PrisonsApiController implements PrisonsApi {

    private final PrisonService prisonService;
    private final Function<@Nullable Short, PrisonsReferenceDataResponse> prisonList;

    public PrisonsApiController(PrisonService prisonService) {
        this.prisonService = prisonService;
        this.prisonList = businessUnit -> prisonService.getPrisonsRefData();
    }

    @Autowired
    public PrisonsApiController(PrisonService prisonService, LegacyPrisonService legacyPrisonService,
                                DynamicConfigService dynamicConfigService) {

        this.prisonService = prisonService;
        this.prisonList = businessUnit -> dynamicConfigService.isLegacyMode()
            ? legacyPrisonService.getPrisonsRefData(businessUnit)
            : prisonService.getPrisonsRefData();
    }

    @Override
    @FeatureToggle(feature = RELEASE_1C, defaultValueProperty = RELEASE_1C_ENABLED_PROPERTY)
    public ResponseEntity<PrisonsPrison> getPrisonById(Long id) {
        log.debug(":GET:getPrisonById: prisonId: {}", id);
        return buildResponse(prisonService.getPrisonById(id));
    }

    @Override
    @FeatureToggle(feature = RELEASE_1C, defaultValueProperty = RELEASE_1C_ENABLED_PROPERTY)
    public ResponseEntity<PrisonsReferenceDataResponse> getPrisonsRefData(
        @Parameter(schema = @Schema(type = "integer", format = "int16")) @Nullable Short businessUnit) {

        log.debug(":GET:getPrisonsRefData");
        return buildResponse(prisonList.apply(businessUnit));
    }
}
