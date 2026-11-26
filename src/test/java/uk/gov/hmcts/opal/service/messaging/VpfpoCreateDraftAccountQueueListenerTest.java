package uk.gov.hmcts.opal.service.messaging;

import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@ExtendWith(MockitoExtension.class)
public class VpfpoCreateDraftAccountQueueListenerTest {

    private static final String PAYLOAD = "payload";

    @Mock
    private TextMessage textMessage;

    @Mock
    private VpfpoCreateDraftAccountConsumerService consumer;

    @InjectMocks
    private VpfpoCreateDraftAccountQueueListener listener;

    @Test
    void onMessage_invokesConsumer() throws JMSException {
        when(textMessage.getText()).thenReturn(PAYLOAD);

        listener.onMessage(textMessage);

        verify(consumer).consume(PAYLOAD);
    }

    @Nested
    class ConditionalTest {

        private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(VpfpoCreateDraftAccountConsumerService.class, () ->
                mock(VpfpoCreateDraftAccountConsumerService.class))
            .withUserConfiguration(VpfpoCreateDraftAccountQueueListener.class);

        @Test
        void shouldCreateListener() {
            contextRunner
                .withPropertyValues(
                    "opal.create-draft-account.service-bus.consumer-enabled=true",
                    "opal.automated-task=")
                .run(context ->
                    assertThat(context).hasSingleBean(VpfpoCreateDraftAccountQueueListener.class));
        }

        @Test
        void shouldNotCreateListener_consumerDisabled() {
            contextRunner
                .withPropertyValues(
                    "opal.create-draft-account.service-bus.consumer-enabled=false",
                    "opal.automated-task=")
                .run(context ->
                    assertThat(context).doesNotHaveBean(VpfpoCreateDraftAccountQueueListener.class));
        }

        @Test
        void shouldNotCreateListener_automatedTask() {
            contextRunner
                .withPropertyValues(
                    "opal.create-draft-account.service-bus.consumer-enabled=true",
                    "opal.automated-task=SomeAutomatedTask")
                .run(context ->
                    assertThat(context).doesNotHaveBean(VpfpoCreateDraftAccountQueueListener.class));
        }
    }
}
