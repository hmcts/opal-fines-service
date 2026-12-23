package uk.gov.hmcts.opal.service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import org.springframework.jms.UncategorizedJmsException;
import org.springframework.jms.core.JmsTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureDisabledException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureFlags;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.config.PaymentCardServiceBusProperties;
import uk.gov.hmcts.opal.dto.PaymentCardRequest;
import uk.gov.hmcts.opal.exception.InterfaceJobQueueException;

@ExtendWith(MockitoExtension.class)
class PaymentCardRequestQueuePublisherImplTest {

    @Mock
    private JmsTemplate jmsTemplate;

    @Mock
    private FeatureToggleApi featureToggleApi;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private PaymentCardServiceBusProperties properties;

    @BeforeEach
    void setUp() throws JMSException {
        properties = new PaymentCardServiceBusProperties();
        properties.setQueueName("payment-card-test-queue");
    }

    @Test
    void publish_throwsFeatureDisabledException_whenBankingInterfacesDisabled() {
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))
            .thenReturn(false);
        var publisher = new PaymentCardRequestQueuePublisherImpl(
            jmsTemplate, objectMapper, featureToggleApi, properties);
        assertThrows(FeatureDisabledException.class,
            () ->  publisher.publish(PaymentCardRequest.builder().build()));
        verify(featureToggleApi).isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES);
        verifyNoInteractions(objectMapper, jmsTemplate);
    }

    @Test
    void publish_wrapsJmsFailureAndPreservesCause() {
        var request = PaymentCardRequest.builder().build();
        var payload = "{}";
        var jmsFailure =
            new UncategorizedJmsException(new JMSException("Unable to publish payment card request message"));
        var publisher = new PaymentCardRequestQueuePublisherImpl(
            jmsTemplate, objectMapper, featureToggleApi,properties);
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))
            .thenReturn(true);
        when(objectMapper.writeValueAsString(request)).thenReturn(payload);
        doThrow(jmsFailure).when(jmsTemplate).convertAndSend(properties.getQueueName(), payload);
        var exception = assertThrows(InterfaceJobQueueException.class,
            () -> publisher.publish(request));

        assertSame(jmsFailure, exception.getCause());
    }

    @Test
    void publish_wrapsSerializationFailureAndSkipsJms() {
        var request = PaymentCardRequest.builder().build();
        var serializationFailure = mock(JacksonException.class);
        var publisher = new PaymentCardRequestQueuePublisherImpl(
            jmsTemplate, objectMapper, featureToggleApi, properties);
        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))
            .thenReturn(true);
        when(objectMapper.writeValueAsString(request)).thenThrow(serializationFailure);
        var exception = assertThrows(IllegalArgumentException.class,
            () -> publisher.publish(request));
        assertSame(serializationFailure, exception.getCause());
        verifyNoInteractions(jmsTemplate);
    }

    @Test
    void publish_sendsOneMessageWithExpectedPaymentCardRequests() {
        var realMapper = new ObjectMapper();
        var publisher = new PaymentCardRequestQueuePublisherImpl(
            jmsTemplate, realMapper, featureToggleApi, properties);

        var firstCardRequest = new PaymentCardRequest.CardRequest(
            10, "TEST-A", "000001", 101, "DEFENDANT", "T A", "Test Debtor A",
            "Test Cardholder A", "Test Address A1", "Test Address A2",
            "Test Address A3", "Test Address A4", "TE1 1ST");

        var secondCardRequest = new PaymentCardRequest.CardRequest(
            20, "TEST-B", "000002", 102, "DEFENDANT", "T B", "Test Debtor B",
            "Test Cardholder B", "Test Address B1", "Test Address B2",
            "Test Address B3", "Test Address B4", "TE2 2ST");

        var request = PaymentCardRequest.builder()
            .domain("FINES")
            .finesInterfaceJobId(42L)
            .paymentCardRequests(List.of(firstCardRequest, secondCardRequest))
            .build();

        when(featureToggleApi.isFeatureEnabled(FeatureFlags.RELEASE_1C_BANKING_INTERFACES))
            .thenReturn(true);

        publisher.publish(request);

        var payload = ArgumentCaptor.forClass(String.class);
        verify(jmsTemplate).convertAndSend(eq(properties.getQueueName()), payload.capture());
        verifyNoMoreInteractions(jmsTemplate);

        var expectedJson = """
            {
              "domain": "FINES",
              "fines_interface_job_id": 42,
              "payment_card_requests": [
                {
                  "business_unit_id": 10,
                  "allpay_client_code": "TEST-A",
                  "account_number": "000001",
                  "debtor_party_id": 101,
                  "debtor_association_type": "DEFENDANT",
                  "debtor_title_initials": "T A",
                  "debtor_name": "Test Debtor A",
                  "name_on_card": "Test Cardholder A",
                  "address_line_1": "Test Address A1",
                  "address_line_2": "Test Address A2",
                  "address_line_3": "Test Address A3",
                  "address_line_4": "Test Address A4",
                  "postcode": "TE1 1ST"
                },
                {
                  "business_unit_id": 20,
                  "allpay_client_code": "TEST-B",
                  "account_number": "000002",
                  "debtor_party_id": 102,
                  "debtor_association_type": "DEFENDANT",
                  "debtor_title_initials": "T B",
                  "debtor_name": "Test Debtor B",
                  "name_on_card": "Test Cardholder B",
                  "address_line_1": "Test Address B1",
                  "address_line_2": "Test Address B2",
                  "address_line_3": "Test Address B3",
                  "address_line_4": "Test Address B4",
                  "postcode": "TE2 2ST"
                }
              ]
            }
            """;
        assertEquals(realMapper.readTree(expectedJson), realMapper.readTree(payload.getValue()));
    }
}
