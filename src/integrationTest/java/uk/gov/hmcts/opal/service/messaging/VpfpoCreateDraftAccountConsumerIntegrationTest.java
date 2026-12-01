package uk.gov.hmcts.opal.service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.qpid.jms.provider.amqp.message.AmqpJmsTextMessageFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@DisplayName("VPFPO Create Draft Account Consumer Integration Test")
@Isolated("Uses shared VPFPO fixture business units")
@Execution(ExecutionMode.SAME_THREAD)
@Sql(scripts = {
    "classpath:db/deleteData/delete_from_vpfpo_draft_account_queue.sql",
    "classpath:db/insertData/insert_into_vpfpo_draft_account_queue.sql"
}, executionPhase = BEFORE_TEST_METHOD)
@Sql(scripts = "classpath:db/deleteData/delete_from_vpfpo_draft_account_queue.sql",
    executionPhase = AFTER_TEST_METHOD)
@TestPropertySource(properties = {
    "opal.create-draft-account.service-bus.consumer-enabled=false",
    "opal.automated-task=",
    "launchdarkly.default-flag-values.release-1c-banking-interfaces=true"
})
public class VpfpoCreateDraftAccountConsumerIntegrationTest extends AbstractIntegrationTest {

    private static final short LJA_CODE = 31801;
    private static final short BUSINESS_UNIT_ID = 31901;
    private static final long ENFORCING_COURT_ID = 991032220001L;
    private static final long DUPLICATE_SOURCE_REFERENCE = 991032240001L;
    private static final long OTHER_SOURCE_REFERENCE = 991032240002L;
    private static final long NEW_SOURCE_REFERENCE = 991032240010L;

    private static final String VALID_PAYLOAD = """
        {
          "business_unit_id": 31801,
          "account_type": "Fixed Penalty",
          "source": "VPFPO",
          "source_reference": 991032240010,
          "account": {
            "account_type": "Fixed Penalty",
            "defendant_type": "adultOrYouthOnly",
            "originator_name": "VPFPO IT CTO",
            "originator_id": 31810,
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
          }
        }
        """;

    @Autowired
    private VpfpoCreateDraftAccountQueueIntegrationTestHelper helper;

    @Autowired
    private VpfpoCreateDraftAccountConsumerService consumer;

    private VpfpoCreateDraftAccountQueueListener listener;
    private List<DraftAccountEntity> existingDrafts = List.of();

    @BeforeEach
    void setUpConsumer() {
        listener = new VpfpoCreateDraftAccountQueueListener(consumer);
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.CREATE_MANAGE_DRAFT_ACCOUNTS);
        SecurityContextHolder.getContext().setAuthentication(userStateStub.getOpalJwtAuthenticationToken());
        existingDrafts = List.of(
            helper.findDraftAccountForRegistration(DraftAccountSource.VPFPO, DUPLICATE_SOURCE_REFERENCE),
            helper.findDraftAccountForRegistration(DraftAccountSource.CPP, OTHER_SOURCE_REFERENCE));
    }

    @AfterEach
    void assertExistingDraftsUnchangedAndClearAuthentication() {
        try {
            existingDrafts.forEach(helper::assertDraftAccountUnchanged);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("AC1/AC7: Persist a draft with the mapped business unit and enforcing court")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_persistsMappedDraftAccount() throws JMSException {
        helper.assertDraftAccountMapping(LJA_CODE, BUSINESS_UNIT_ID, ENFORCING_COURT_ID);

        consume(VALID_PAYLOAD);

        helper.assertSideEffects();
        DraftAccountEntity created = helper.findDraftAccountForRegistration(
            DraftAccountSource.VPFPO, NEW_SOURCE_REFERENCE);
        ObjectNode expectedAccount = (ObjectNode) objectMapper.readTree(VALID_PAYLOAD).path("account");
        expectedAccount.put("enforcement_court_id", ENFORCING_COURT_ID);
        assertThat(objectMapper.readTree(created.getAccount())).isEqualTo(expectedAccount);
    }

    @Test
    @DisplayName("AC2: Discard an existing source/reference duplicate without changing the draft")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsExistingDuplicate() throws JMSException {
        ObjectNode payload = validPayload(DUPLICATE_SOURCE_REFERENCE, LJA_CODE);
        ObjectNode defendant = (ObjectNode) payload.path("account").path("defendant");
        defendant.put("surname", "Changed");
        Logger logger = (Logger) LoggerFactory.getLogger("opal.VpfopCreateDraftAccountConsumer");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            consume(payload.toString());

            helper.assertNoSideEffects();
            assertThat(helper.countDraftAccountsForRegistration(DraftAccountSource.VPFPO, DUPLICATE_SOURCE_REFERENCE))
                .isEqualTo(1);
            assertThat(appender.list).anySatisfy(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                assertThat(event.getFormattedMessage()).contains("This message was not processed");
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {NEW_SOURCE_REFERENCE, OTHER_SOURCE_REFERENCE})
    @DisplayName("AC2: Accept registrations when either part of the source/reference pair differs")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_allowsDistinctSourceReferencePairs(long sourceReference) throws JMSException {
        consume(validPayload(sourceReference, LJA_CODE).toString());

        helper.assertSideEffects(sourceReference, BUSINESS_UNIT_ID, ENFORCING_COURT_ID);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPayloads")
    @DisplayName("AC3: Discard invalid payloads without persisting a draft")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsInvalidAccountWithoutPersistence(String scenario, String payload) {
        Throwable failure = catchThrowable(() -> consume(payload));

        helper.assertNoSideEffects();
        assertThat(failure).as("%s should be discarded without failing the listener", scenario).isNull();
    }

    @ParameterizedTest
    @ValueSource(shorts = {31803, 31804, 31805, 31899})
    @DisplayName("AC4/AC7: Discard registrations with an absent or incomplete mapping")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_discardsIncompleteMapping(short ljaCode) {
        helper.assertNoDraftAccountMapping(ljaCode);

        Throwable failure = catchThrowable(() -> consume(validPayload(NEW_SOURCE_REFERENCE, ljaCode).toString()));

        helper.assertNoSideEffects();
        assertThat(failure).as("LJA %s should be discarded without failing the listener", ljaCode).isNull();
    }

    @Test
    @DisplayName("AC2: Concurrent registrations with the same source/reference create one draft")
    @JiraEpic("PO-7459")
    @JiraStory("PO-10322")
    void consume_concurrentDuplicatesCreateOneDraft() throws Exception {
        CountDownLatch readyToConsume = new CountDownLatch(2);
        CountDownLatch startConsuming = new CountDownLatch(1);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<Void> delivery = () -> {
            readyToConsume.countDown();
            if (!startConsuming.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start concurrent deliveries");
            }
            consumeWithAuthentication(authentication, VALID_PAYLOAD);
            return null;
        };

        try {
            final Future<?> first = executor.submit(delivery);
            final Future<?> second = executor.submit(delivery);
            assertThat(readyToConsume.await(10, TimeUnit.SECONDS)).as("Both deliveries are ready").isTrue();
            startConsuming.countDown();
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);

            helper.assertSideEffects();
        } finally {
            startConsuming.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).as("Consumer threads stopped").isTrue();
        }
    }

    private void consume(String payload) throws JMSException {
        TextMessage message = new AmqpJmsTextMessageFacade().asJmsMessage();
        message.setText(payload);
        listener.onMessage(message);
    }

    private void consumeWithAuthentication(Authentication authentication, String payload) throws JMSException {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        try {
            consume(payload);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static ObjectNode validPayload(long sourceReference, short ljaCode) {
        ObjectNode payload = (ObjectNode) ToJsonString.toJsonNode(VALID_PAYLOAD);
        payload.put("source_reference", sourceReference);
        payload.put("business_unit_id", ljaCode);
        return payload;
    }

    private static Stream<Arguments> invalidPayloads() {
        Stream<Arguments> missingEnvelopeFields = Stream.of(
            "business_unit_id", "account", "account_type", "source", "source_reference"
        ).map(field -> {
            ObjectNode payload = validPayload(NEW_SOURCE_REFERENCE, LJA_CODE);
            payload.remove(field);
            return Arguments.of("Missing " + field, payload.toString());
        });
        ObjectNode missingAddress = validPayload(NEW_SOURCE_REFERENCE, LJA_CODE);
        ((ObjectNode) missingAddress.path("account").path("defendant")).remove("address_line_1");
        ObjectNode invalidOffence = validPayload(NEW_SOURCE_REFERENCE, LJA_CODE);
        ((ObjectNode) invalidOffence.path("account").path("offences").get(0)).put("offence_id", "invalid");
        return Stream.concat(missingEnvelopeFields, Stream.of(
            Arguments.of("Malformed JSON", "{invalid"),
            Arguments.of("Missing defendant address", missingAddress.toString()),
            Arguments.of("Invalid offence ID", invalidOffence.toString())));
    }
}
