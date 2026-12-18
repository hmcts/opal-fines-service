package uk.gov.hmcts.opal.service.opal;

import static uk.gov.hmcts.opal.dto.PdplIdentifierType.MINOR_CREDITOR;
import static uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory.COLLECTION;
import static uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory.CONSULTATION;

import java.time.Clock;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;

@Service
@Slf4j(topic = "opal.pdplLoggingService")
public class MinorCreditorPdplLoggingService extends AbstractPdplLoggingService {

    private static final String BUSINESS_IDENTIFIER = "View Minor Creditor";
    private static final String UPDATE_BUSINESS_IDENTIFIER = "Update Minor Creditor";
    private static final String REPAYMENT_BUSINESS_IDENTIFIER = "Repay Suspense Item to Third Party - Minor Creditor";
    private static final String QUEUE_FAILURE_MESSAGE = "Unable to queue PDPO log for minor creditor";
    private static final String UPDATE_QUEUE_FAILURE_MESSAGE = "Unable to queue PDPO log for minor creditor update";

    public MinorCreditorPdplLoggingService(LoggingService loggingService, Clock clock) {
        super(loggingService, clock);
    }

    public void logIndividualMinorCreditor(UserState userState, MinorCreditorAccountResponse response) {
        if (!isIndividualMinorCreditor(response)) {
            return;
        }

        ParticipantIdentifier minorCreditor = participant(response.getCreditorAccountId().toString(),
            MINOR_CREDITOR);
        logPdplOrThrow(BUSINESS_IDENTIFIER, CONSULTATION, List.of(minorCreditor), null, userState.getUserId(),
            QUEUE_FAILURE_MESSAGE);
    }

    public void logUpdate(Long creditorAccountId, UserState userState) {
        logPdplOrThrow(UPDATE_BUSINESS_IDENTIFIER, PersonalDataProcessingCategory.ALTERATION,
            List.of(participant(creditorAccountId.toString(), PdplIdentifierType.MINOR_CREDITOR)), null,
            userState, UPDATE_QUEUE_FAILURE_MESSAGE);
    }

    public void logSuspenseRepaymentAfterCommit(Long creditorAccountId, Long userId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    if (!logPdpl(REPAYMENT_BUSINESS_IDENTIFIER, COLLECTION,
                        List.of(participant(creditorAccountId.toString(), MINOR_CREDITOR)), null, userId)) {
                        log.warn("Unable to queue PDPO log for suspense repayment");
                    }
                } catch (RuntimeException ex) {
                    log.warn("Unable to queue PDPO log for suspense repayment ({})", ex.getClass().getSimpleName());
                }
            }
        });
    }

    private boolean isIndividualMinorCreditor(MinorCreditorAccountResponse response) {
        return response != null
            && response.getPartyDetails() != null
            && Boolean.FALSE.equals(response.getPartyDetails().getOrganisationFlag());
    }
}
