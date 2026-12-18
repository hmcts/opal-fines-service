package uk.gov.hmcts.opal.service.opal;

import java.time.Clock;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.util.FeatureFlags;

@Service
@Slf4j(topic = "opal.pdplLoggingService")
public class InterfaceJobProcessedFileSummaryPdplLoggingService extends AbstractPdplLoggingService {

    private static final String BUSINESS_IDENTIFIER = "View File Processing Summary";

    private final FeatureToggleApi featureToggleApi;

    public InterfaceJobProcessedFileSummaryPdplLoggingService(LoggingService loggingService, Clock clock,
        FeatureToggleApi featureToggleApi) {
        super(loggingService, clock);
        this.featureToggleApi = featureToggleApi;
    }

    public void logView(UserStateV2 userState, List<Long> interfaceMessageList) {
        List<ParticipantIdentifier> payers = interfaceMessageList.stream()
            .map(interfaceMessageId -> ParticipantIdentifier.builder()
                .identifier(interfaceMessageId.toString())
                .type(PdplIdentifierType.PAYER)
                .build())
            .toList();

        if (featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false)) {
            logPdplOrThrow(BUSINESS_IDENTIFIER, PersonalDataProcessingCategory.CONSULTATION,
                payers, null, userState.getUserId(), "Unable to queue file processing summary PDPO log");
            return;
        }

        try {
            boolean sent = logPdpl(BUSINESS_IDENTIFIER, PersonalDataProcessingCategory.CONSULTATION,
                payers, null, userState.getUserId());
            if (!sent) {
                log.error("Unable to submit PDPO log for {}", BUSINESS_IDENTIFIER);
            }
        } catch (RuntimeException e) {
            log.error("Unable to submit PDPO log for {}", BUSINESS_IDENTIFIER, e);
        }
    }
}
