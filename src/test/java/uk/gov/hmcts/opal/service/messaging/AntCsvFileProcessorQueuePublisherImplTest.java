package uk.gov.hmcts.opal.service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.jms.JMSException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jms.JmsException;
import org.springframework.jms.UncategorizedJmsException;
import org.springframework.jms.core.JmsTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.config.AntCsvProcessorServiceBusProperties;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage.AprRecords;
import uk.gov.hmcts.opal.exception.AntCsvFileProcessorQueueException;

@ExtendWith(MockitoExtension.class)
public class AntCsvFileProcessorQueuePublisherImplTest {

    private static final String QUEUE_NAME = "test-ant-csv-file-processor-queue";

    @Mock
    private JmsTemplate jmsTemplate;

    @Mock
    private FeatureToggleApi featureToggleApi;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private AntCsvProcessorServiceBusProperties properties;
    private AntCsvFileProcessorQueuePublisherImpl publisher;

    @BeforeEach
    void setUp() {
        properties = new AntCsvProcessorServiceBusProperties();
        properties.setQueueName(QUEUE_NAME);

        publisher = new AntCsvFileProcessorQueuePublisherImpl(jmsTemplate, objectMapper, properties, featureToggleApi);
    }

    @Test
    void publish_rejectsWhenBankingInterfacesAreDisabled() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)).thenReturn(false);
        publisher = new AntCsvFileProcessorQueuePublisherImpl(jmsTemplate, mapper, properties, featureToggleApi);

        assertThrows(FeatureDisabledException.class, () -> publisher.publish(createMessage()));

        verifyNoInteractions(mapper, jmsTemplate);
    }

    @Test
    void publish_sendsExpectedJsonToConfiguredQueue() {
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)).thenReturn(true);

        publisher.publish(createMessage());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(jmsTemplate).convertAndSend(eq(QUEUE_NAME), payload.capture());
        verifyNoMoreInteractions(jmsTemplate);

        String expectedJson = """
            {
              "domain": "fines",
              "fines_interface_job_id": 42,
              "business_unit_id": 10,
              "alternate_payment_references": [
                {
                  "accounting_division": "001",
                  "child_account_or_apr": "000001",
                  "category": "A",
                  "parent_account": "000101",
                  "parent_category": "B",
                  "closed_status": "N",
                  "date_close_status": "2026-12-01",
                  "insert_date": "2026-11-01",
                  "update_date": "2026-12-02",
                  "status": "A",
                  "relationship": "C"
                }
              ]
            }
            """;
        assertEquals(objectMapper.readTree(expectedJson), objectMapper.readTree(payload.getValue()));
    }

    @Test
    void publish_propagatesSendFailure() {
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)).thenReturn(true);
        JmsException failure = new UncategorizedJmsException(new JMSException("Send failed"));
        doThrow(failure).when(jmsTemplate).convertAndSend(eq(QUEUE_NAME), anyString());

        AntCsvFileProcessorQueueException exception = assertThrows(
            AntCsvFileProcessorQueueException.class, () -> publisher.publish(createMessage()));

        assertSame(failure, exception.getCause());
        verify(jmsTemplate).convertAndSend(eq(QUEUE_NAME), anyString());
        verifyNoMoreInteractions(jmsTemplate);
    }

    @Test
    void publish_doesNotSendWhenSerializationFails() {
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES)).thenReturn(true);
        AntCsvFileProcessorQueueMessage message = createMessage();
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        JacksonException failure = new JacksonException("Serialization failed") {};
        when(failingMapper.writeValueAsString(message)).thenThrow(failure);

        publisher = new AntCsvFileProcessorQueuePublisherImpl(jmsTemplate, failingMapper, properties, featureToggleApi);

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> publisher.publish(message));

        assertSame(failure, exception.getCause());
        verifyNoInteractions(jmsTemplate);
    }

    private AntCsvFileProcessorQueueMessage createMessage() {
        return AntCsvFileProcessorQueueMessage.builder()
            .domain("fines")
            .finesInterfaceJobId(42L)
            .businessUnitId((short)10)
            .alternatePaymentReferences(List.of(
                AprRecords.builder()
                    .accountingDivision("001")
                    .childAccountOrApr("000001")
                    .category("A")
                    .parentAccount("000101")
                    .parentCategory("B")
                    .closedStatus("N")
                    .dateCloseStatus("2026-12-01")
                    .insertDate("2026-11-01")
                    .updateDate("2026-12-02")
                    .status("A")
                    .relationship("C")
                    .build()))
            .build();
    }
}
