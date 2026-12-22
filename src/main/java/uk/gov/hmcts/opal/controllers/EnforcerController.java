package uk.gov.hmcts.opal.controllers;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.generated.http.api.EnforcersApi;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersReferenceDataResponse;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.service.proxy.EnforcerServiceProxy;

@RestController
@RequiredArgsConstructor
public class EnforcerController implements EnforcersApi {

    private final EnforcerServiceProxy enforcerServiceProxy;

    @Override
    public ResponseEntity<EnforcersObject> getEnforcerById(Long enforcerId) {
        return ResponseEntity.ok(enforcerServiceProxy.getEnforcerById(enforcerId));
    }

    @Override
    public ResponseEntity<EnforcersObject> getEnforcerByCode(Short enforcerCode) {
        return ResponseEntity.ok(enforcerServiceProxy.getEnforcerByCode(enforcerCode));
    }

    @Override
    public ResponseEntity<List<EnforcersObject>> postEnforcersSearch(EnforcersSearchCriteria criteria) {
        return ResponseEntity.ok(enforcerServiceProxy.searchEnforcers(criteria));
    }

    @Override
    public ResponseEntity<EnforcersReferenceDataResponse> getEnforcersRefData(@Nullable String filter) {
        return ResponseEntity.ok(enforcerServiceProxy.getReferenceData(filter));
    }
}
