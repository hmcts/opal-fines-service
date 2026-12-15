package uk.gov.hmcts.opal.service.opal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.common.logging.LogUtil;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;

@ExtendWith(MockitoExtension.class)
@DisplayName("PO-2576 PDPO logging tests")
class InterfaceJobProcessedFileSummaryPdplLoggingServiceTest {

    @Mock
    private LoggingService loggingService;
    @Mock
    private UserStateV2 userState;
    private static final Long USER_ID = 42L;

    @Test
    @DisplayName("PO-2576 - maps the payer consultation log")
    void logsConsultationWithPayerAndUserDetails() {
        // Arrange
        final ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        OffsetDateTime now = OffsetDateTime.parse("2026-08-24T10:15:30Z");
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
        when(userState.getUserId()).thenReturn(USER_ID);

        InterfaceJobProcessedFileSummaryPdplLoggingService service =
            new InterfaceJobProcessedFileSummaryPdplLoggingService(
                loggingService, Clock.fixed(now.toInstant(), ZoneOffset.UTC));

        try (MockedStatic<LogUtil> logUtil = Mockito.mockStatic(LogUtil.class)) {
            logUtil.when(LogUtil::getIpAddress).thenReturn("192.0.2.10");

            // Act
            service.logView(userState, List.of(1001L, 1002L));
        }

        // Assert
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        PersonalDataProcessingLogDetails details = captor.getValue();
        final List<ParticipantIdentifier> payers = details.getIndividuals();

        assertEquals("View File Processing Summary", details.getBusinessIdentifier());
        assertEquals(PersonalDataProcessingCategory.CONSULTATION, details.getCategory());
        assertEquals("192.0.2.10", details.getIpAddress());
        assertEquals(now, details.getCreatedAt());
        assertEquals("42", details.getCreatedBy().getIdentifier());
        assertEquals(PdplIdentifierType.OPAL_USER_ID, details.getCreatedBy().getType());
        assertEquals(List.of("1001", "1002"), payers.stream()
            .map(ParticipantIdentifier::getIdentifier)
            .toList());
        assertEquals(List.of(PdplIdentifierType.PAYER, PdplIdentifierType.PAYER),
            payers.stream().map(ParticipantIdentifier::getType).toList());
        assertNull(details.getRecipient());
    }

    @Test
    @DisplayName("PO-11857 - propagates logging integration failures")
    void propagatesLoggingIntegrationFailures() {
        // Arrange
        when(userState.getUserId()).thenReturn(USER_ID);
        doThrow(new RuntimeException("logging unavailable"))
            .when(loggingService).personalDataAccessLogAsync(any());
        InterfaceJobProcessedFileSummaryPdplLoggingService service =
            new InterfaceJobProcessedFileSummaryPdplLoggingService(loggingService, Clock.systemUTC());

        // Act
        assertThrows(PdplLoggingException.class, () -> service.logView(userState, List.of(1001L)));

        // Assert
        verify(loggingService).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("PO-11857 - propagates a library retry exhaustion result")
    void propagatesLoggingRetryExhaustion() {
        // Arrange
        when(userState.getUserId()).thenReturn(USER_ID);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);
        InterfaceJobProcessedFileSummaryPdplLoggingService service =
            new InterfaceJobProcessedFileSummaryPdplLoggingService(loggingService, Clock.systemUTC());

        // Act
        assertThrows(PdplLoggingException.class, () -> service.logView(userState, List.of(1001L)));

        // Assert
        verify(loggingService).personalDataAccessLogAsync(any());
    }
}
