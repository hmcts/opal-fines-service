package uk.gov.hmcts.opal.controllers;

import static uk.gov.hmcts.opal.util.HttpUtil.buildResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.opal.generated.http.api.ProsecutorsApi;
import uk.gov.hmcts.opal.generated.model.ProsecutorsObject;
import uk.gov.hmcts.opal.generated.model.ProsecutorsReferenceDataResponse;
import uk.gov.hmcts.opal.service.proxy.ProsecutorServiceProxy;

@RestController
@Slf4j(topic = "opal.ProsecutorController")
@RequiredArgsConstructor
public class ProsecutorController implements ProsecutorsApi {

    private final ProsecutorServiceProxy prosecutorServiceProxy;

    @Override
    public ResponseEntity<ProsecutorsObject> getProsecutorById(String prosecutorId) {
        log.debug(":GET:getProsecutorById: prosecutorId: {}", prosecutorId);
        return buildResponse(prosecutorServiceProxy.getProsecutorByKey(prosecutorId));
    }

    @Override
    public ResponseEntity<ProsecutorsReferenceDataResponse> getProsecutorsRefData(@Nullable String q) {
        log.debug(":GET:getProsecutorsRefData: q: {}", q);
        return buildResponse(prosecutorServiceProxy.getProsecutorsRefData(q));
    }
}
