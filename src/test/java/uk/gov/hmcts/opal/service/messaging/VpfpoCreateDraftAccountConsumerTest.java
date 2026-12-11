package uk.gov.hmcts.opal.service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserAuthenticationService;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserEnum;
import uk.gov.hmcts.opal.dto.AddDraftAccountRequestDto;
import uk.gov.hmcts.opal.dto.DraftAccountMapping;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.service.DraftAccountService;

@ExtendWith(MockitoExtension.class)
public class VpfpoCreateDraftAccountConsumerTest {

    private static final short LJA_CODE = 31801;
    private static final short BUSINESS_UNIT_ID = 31901;
    private static final long ENFORCING_COURT_ID = 991032220001L;
    private static final long NEW_SOURCE_REFERENCE = 991032240010L;

    @Spy
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private DraftAccountService draftAccountService;

    @Mock
    private DraftAccountRepository draftAccountRepository;

    @Mock
    private OpalLocalJusticeAreaRepository repository;

    @Mock
    private SystemUserAuthenticationService systemUserAuthenticationService;

    @InjectMocks
    private VpfpoCreateDraftAccountConsumer service;

    @Test
    void consume_submitsMappedDraftAccount() {
        when(draftAccountRepository.existsBySourceAndSourceReference(DraftAccountSource.VPFPO, NEW_SOURCE_REFERENCE))
            .thenReturn(false);
        when(repository.findDraftAccountMappingByLjaCode(LJA_CODE))
            .thenReturn(Optional.of(new DraftAccountMapping(BUSINESS_UNIT_ID, ENFORCING_COURT_ID)));
        when(systemUserAuthenticationService.setupAsSystemUser(SystemUserEnum.OPAL_SYSTEM_USER))
            .thenReturn(null);

        String payload = validPayload();
        service.consume(payload);

        ArgumentCaptor<AddDraftAccountRequestDto> captor = ArgumentCaptor.forClass(AddDraftAccountRequestDto.class);
        verify(draftAccountService).submitDraftAccount(captor.capture());

        AddDraftAccountRequestDto submitted = captor.getValue();
        assertThat(submitted.getBusinessUnitId()).isEqualTo(BUSINESS_UNIT_ID);
        assertThat(submitted.getSource()).isEqualTo(DraftAccountSource.VPFPO);
        assertThat(submitted.getSourceReference()).isEqualTo(NEW_SOURCE_REFERENCE);
        assertThat(submitted.getAccountType()).isEqualTo(DraftAccountType.FIXED_PENALTY);
        assertThat(submitted.getAccountStatus()).isEqualTo(DraftAccountStatus.SUBMITTED);
        assertThat(submitted.getCreatedDate()).isEqualTo(OffsetDateTime.parse("2026-11-01T09:00:00Z"));
        assertThat(submitted.getStatusMessage()).isEqualTo("Awaiting validation");
        assertThat(submitted.getDraftAccountId()).isNull();
        assertThat(submitted.getValidatedDate()).isNull();
        assertThat(submitted.getTimelineData()).isNull();

        ObjectNode expectedAccount = (ObjectNode) objectMapper.readTree(payload).path("account");
        expectedAccount.put("enforcement_court_id", ENFORCING_COURT_ID);
        assertThat(objectMapper.readTree(submitted.getAccount())).isEqualTo(expectedAccount);
        assertThat(objectMapper.readTree(submitted.getAccountSnapshot()))
            .isEqualTo(objectMapper.readTree(payload).path("account_snapshot"));
    }

    @Test
    void consume_discardsDuplicateAndLogs() {
        Logger logger = (Logger) LoggerFactory.getLogger("opal.VpfopCreateDraftAccountConsumer");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        String payload = validPayload();

        when(draftAccountRepository.existsBySourceAndSourceReference(DraftAccountSource.VPFPO, NEW_SOURCE_REFERENCE))
            .thenReturn(true);

        try {
            service.consume(payload);

            verifyNoInteractions(repository, draftAccountService);
            assertThat(appender.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                assertThat(event.getFormattedMessage()).contains(
                    "This message was not processed",
                    "duplicate source=VPFPO",
                    "source_reference=" + NEW_SOURCE_REFERENCE);
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void consume_discardsInvalidPayloadAndLogs() {
        assertPayloadDiscarded(payloadMissingAccount(), "VPFPO draft account message payload could not be parsed");
    }

    @Test
    void consume_discardsMalformedPayloadAndLogs() {
        assertPayloadDiscarded("{\"malformed\": \"payload\"",
            "VPFPO draft account message payload could not be parsed");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void consume_discardsNullOrBlankPayloadAndLogs(String payload) {
        assertPayloadDiscarded(payload, "VPFPO draft account message payload is null or blank");
    }

    @Test
    void consume_discardsMissingMapping() {
        when(repository.findDraftAccountMappingByLjaCode(LJA_CODE))
            .thenReturn(Optional.empty());

        service.consume(validPayload());

        verifyNoInteractions(draftAccountService);
    }

    private void assertPayloadDiscarded(String payload, String expectedMessage) {
        Logger logger = (Logger) LoggerFactory.getLogger("opal.VpfopCreateDraftAccountConsumer");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            assertThatCode(() -> service.consume(payload)).doesNotThrowAnyException();

            verifyNoInteractions(draftAccountRepository, repository, draftAccountService,
                systemUserAuthenticationService);
            assertThat(appender.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                assertThat(event.getFormattedMessage()).isEqualTo(expectedMessage);
                assertThat(event.getThrowableProxy()).isNull();
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private String validPayload() {
        return validPayloadNode().toString();
    }

    private String payloadMissingAccount() {
        ObjectNode payload = validPayloadNode();
        payload.remove("account");

        return payload.toString();
    }

    private ObjectNode validPayloadNode() {
        return (ObjectNode) objectMapper.readTree("""
            {
              "business_unit_id": %d,
              "created_at": "2026-11-01T09:00:00Z",
              "account_type": "Fixed Penalty",
              "account_status": "Submitted",
              "status_message": "Awaiting validation",
              "source": "VPFPO",
              "source_reference": %d,
              "account": {
                "account_type": "Fixed Penalty",
                "defendant_type": "adultOrYouthOnly",
                "originator_name": "VPFPO IT CTO",
                "originator_id": 9213,
                "originator_type": "FP",
                "prosecutor_case_reference": "VPFPO-IT-NEW",
                "enforcement_court_id": 999,
                "payment_card_request": false,
                "account_sentence_date": "2026-11-01",
                "defendant": {
                  "company_flag": false,
                  "forenames": "Alex",
                  "surname": "Example",
                  "dob": "1980-01-02",
                  "address_line_1": "1 Example Street",
                  "post_code": "AB1 2CD"
                },
                "offences": [{
                  "date_of_sentence": "2026-11-01",
                  "offence_id": 10322001,
                  "impositions": [{"result_id": "VPFPI", "amount_imposed": 120.50, "amount_paid": 0}]
                }],
                "fp_ticket_detail": {"notice_number": "VPFPO-IT-NEW", "place_of_offence": "Example Road"},
                "payment_terms": {"payment_terms_type_code": "B"}
              },
              "account_snapshot": {
                "defendant_name": "Example, Alex",
                "date_of_birth": "1980-01-02",
                "created_date": "2026-11-01T09:00:00Z",
                "account_type": "Fixed Penalty",
                "submitted_by": "VPFPO_IT",
                "submitted_by_name": "VPFPO Integration Test",
                "business_unit_name": "VPFPO IT Main BU"
              }
            }
            """.formatted(LJA_CODE, NEW_SOURCE_REFERENCE));
    }
}
