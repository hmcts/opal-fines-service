package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.cucumber.java.Scenario;
import io.restassured.builder.ResponseBuilder;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;

class PrisonConsumptionStepDefTest {
    private static final String TOPIC = BaseStepDef.getTestUrl() + "/testing-support/ref-data/topic?triggerPull=true";
    private PrisonConsumptionContext.State state;
    private RequestSpecification requests;
    private PrisonConsumptionStepDef steps;

    @BeforeEach
    void setup() {
        PrisonConsumptionContext.reset();
        state = PrisonConsumptionContext.current();
        state.settings = new Settings(Duration.ofSeconds(1), Duration.ofMillis(1));
        state.api = mock(PrisonApiFixture.class);
        var first = PrisonMessageFixture.baseline("P11091-request-A");
        var second = PrisonMessageFixture.baseline("P11091-request-B");
        state.expected.put(first.name(), first);
        state.expected.put(second.name(), second);
        requests = mock(RequestSpecification.class);
        when(requests.config(any())).thenReturn(requests);
        when(requests.body(anyMap())).thenReturn(requests);
        steps = new PrisonConsumptionStepDef() {
            @Override
            protected RequestSpecification authorisedJsonRequest() {
                return requests;
            }
        };
    }

    @AfterEach
    void clearContext() {
        PrisonConsumptionContext.clear();
    }

    @Test
    void initialAndRepeatPublicationsRequestImmediatePull() {
        when(requests.post(TOPIC)).thenReturn(new ResponseBuilder().setStatusCode(202).setBody("{}").build());
        steps.publish();
        assertThat(state.publicationPending).isTrue();
        final var originalMessage = state.lastMessage.id();
        state.publicationPending = false;
        long id = 41;
        for (var name : state.expected.keySet()) {
            var identity = new Identity(++id, name);
            state.created.put(name, identity);
            when(state.api.findByName(name)).thenReturn(Optional.of(identity));
        }

        steps.republishBatch();

        verify(requests, times(2)).post(TOPIC);
        assertThat(state.lastMessage.id()).isNotEqualTo(originalMessage);
        assertThat(state.publicationPending).isTrue();
        assertThat(state.expected.values()).allSatisfy(record ->
            assertThat(record.address().line1()).isEqualTo("Republished " + state.runId));
    }

    @Test
    void confirmedSchemaRejectionDoesNotPollWhenAbsenceAssertionFails() {
        when(requests.post(TOPIC)).thenReturn(new ResponseBuilder().setStatusCode(400)
            .setContentType("application/problem+json")
            .setBody("{\"type\":\"https://hmcts.gov.uk/problems/json-schema-validation\"}").build());
        steps.publishWithEmptyAddressType();
        when(state.api.findByName("P11091-request-A")).thenThrow(new AssertionError("Absence check failed"));

        assertThatThrownBy(steps::assertNoPublishedRows).isInstanceOf(AssertionError.class)
            .hasMessage("Absence check failed");
        var scenario = mock(Scenario.class);
        when(scenario.isFailed()).thenReturn(true);
        new PrisonConsumptionHooks().afterScenario(scenario);

        verify(requests).post(TOPIC);
        verify(state.api, never()).awaitPublication(anyList(), eq(state.settings), anyLong());
        verify(state.api, never()).deleteOwned(any());
        assertThat(PrisonConsumptionContext.current()).isNotSameAs(state);
    }

    @Test
    void uncertainPublicationStillRequiresObservation() {
        when(requests.post(TOPIC)).thenThrow(new IllegalStateException("Connection lost"));

        assertThatThrownBy(steps::publish).isInstanceOf(IllegalStateException.class).hasMessage("Connection lost");

        assertThat(state.publicationPending).isTrue();
        assertThat(state.expected).hasSize(2);
    }
}
