package uk.gov.hmcts.opal.service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage;
import uk.gov.hmcts.opal.dto.AntCsvFileProcessorQueueMessage.AprRecords;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@ActiveProfiles("integration")
@DisplayName("ANT CSV File Processor Queue Publisher Impl Integration Test")
@TestPropertySource(properties = {
    "launchdarkly.enabled=false",
    "launchdarkly.default-flag-values.release-1c-banking-interfaces=true",
    "opal.ant-csv-processor.service-bus.queue-name=test-ant-csv-queue"
})
public class AntCsvFileProcessorQueuePublisherImplIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AntCsvFileProcessorQueuePublisherImpl publisher;

    @MockitoSpyBean(name = "interfaceJobPublisherJmsTemplate")
    private JmsTemplate jmsTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @JiraEpic("PO-9027")
    @JiraStory("PO-11442")
    @DisplayName("Publishes the ANT CSV payload through the configured JMS template")
    void publish_sendsPayloadToConfiguredQueue() {
        doNothing().when(jmsTemplate).convertAndSend(eq("test-ant-csv-queue"), anyString());

        publisher.publish(message());

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(jmsTemplate).convertAndSend(eq("test-ant-csv-queue"), text.capture());
        JsonNode payload = objectMapper.readTree(text.getValue());
        assertEquals("fines", payload.required("domain").stringValue());
        assertEquals(42L, payload.required("fines_interface_job_id").longValue());
        assertEquals(10, payload.required("business_unit_id").intValue());
        assertEquals("000001", payload.required("alternate_payment_references")
            .required(0).required("child_account_or_apr").stringValue());
    }

    private AntCsvFileProcessorQueueMessage message() {
        return AntCsvFileProcessorQueueMessage.builder()
            .domain("fines")
            .finesInterfaceJobId(42L)
            .businessUnitId((short)10)
            .alternatePaymentReferences(List.of(AprRecords.builder().childAccountOrApr("000001").build()))
            .build();
    }
}
