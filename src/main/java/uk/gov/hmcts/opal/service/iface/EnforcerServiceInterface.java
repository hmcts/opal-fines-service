package uk.gov.hmcts.opal.service.iface;

import java.util.List;
import org.jspecify.annotations.Nullable;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersReferenceDataResponse;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;

public interface EnforcerServiceInterface {

    EnforcersObject getEnforcerById(Long enforcerId);

    EnforcersObject getEnforcerByCode(Short enforcerCode);

    List<EnforcersObject> searchEnforcers(EnforcersSearchCriteria criteria);

    EnforcersReferenceDataResponse getReferenceData(@Nullable String filter);
}
