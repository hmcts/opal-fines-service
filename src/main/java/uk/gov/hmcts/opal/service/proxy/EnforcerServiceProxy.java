package uk.gov.hmcts.opal.service.proxy;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersReferenceDataResponse;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.service.iface.EnforcerServiceInterface;
import uk.gov.hmcts.opal.service.legacy.LegacyEnforcerService;
import uk.gov.hmcts.opal.service.opal.DynamicConfigService;
import uk.gov.hmcts.opal.service.opal.OpalEnforcerService;

@Service
@RequiredArgsConstructor
public class EnforcerServiceProxy implements EnforcerServiceInterface, ProxyInterface {

    private final OpalEnforcerService opalEnforcerService;
    private final LegacyEnforcerService legacyEnforcerService;
    private final DynamicConfigService dynamicConfigService;

    private EnforcerServiceInterface getCurrentModeService() {
        return isLegacyMode(dynamicConfigService) ? legacyEnforcerService : opalEnforcerService;
    }

    @Override
    public EnforcersObject getEnforcerById(Long enforcerId) {
        return getCurrentModeService().getEnforcerById(enforcerId);
    }

    @Override
    public EnforcersObject getEnforcerByCode(Short enforcerCode) {
        return getCurrentModeService().getEnforcerByCode(enforcerCode);
    }

    @Override
    public List<EnforcersObject> searchEnforcers(EnforcersSearchCriteria criteria) {
        return getCurrentModeService().searchEnforcers(criteria);
    }

    @Override
    public EnforcersReferenceDataResponse getReferenceData(@Nullable String filter) {
        return getCurrentModeService().getReferenceData(filter);
    }
}
