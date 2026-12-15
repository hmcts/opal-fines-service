package uk.gov.hmcts.opal.service.opal;

import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;

@Service
public class InterfaceJobProcessedFileSummaryPdplLoggingService extends AbstractPdplLoggingService {

    private static final String BUSINESS_IDENTIFIER = "View File Processing Summary";

    public InterfaceJobProcessedFileSummaryPdplLoggingService(LoggingService loggingService, Clock clock) {
        super(loggingService, clock);
    }

    public void logView(UserStateV2 userState, List<Long> interfaceMessageList) {
        List<ParticipantIdentifier> payers = interfaceMessageList.stream()
            .map(interfaceMessageId -> ParticipantIdentifier.builder()
                .identifier(interfaceMessageId.toString())
                .type(PdplIdentifierType.PAYER)
                .build())
            .toList();

        logPdplOrThrow(BUSINESS_IDENTIFIER, PersonalDataProcessingCategory.CONSULTATION,
            payers, null, userState.getUserId(), "Unable to queue file processing summary PDPO log");
    }
}
