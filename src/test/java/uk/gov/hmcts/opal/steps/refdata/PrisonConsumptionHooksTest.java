package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.cucumber.java.Scenario;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

class PrisonConsumptionHooksTest {
    private PrisonConsumptionContext.State state;
    private final RecordData row = PrisonMessageFixture.baseline("PO-11091 Test Prison");
    private final Identity identity = new Identity(42, row.name());
    private final Scenario scenario = mock(Scenario.class);

    @BeforeEach
    void setup() {
        PrisonConsumptionContext.reset();
        state = PrisonConsumptionContext.current();
        state.settings = new Settings(Duration.ofMillis(100), Duration.ofMillis(1));
        state.api = mock(PrisonApiFixture.class);
        state.register(PrisonMessageFixture.create(List.of(row)), List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), identity));
    }

    @AfterEach
    void clear() {
        PrisonConsumptionContext.clear();
    }

    @Test
    void observesPublicationBeforeDeletingAndClearsScenarioState() {
        new PrisonConsumptionHooks().afterScenario(scenario);

        var order = inOrder(state.api);
        order.verify(state.api).awaitPublication(eq(List.of(row)), eq(state.settings), anyLong());
        order.verify(state.api).deleteOwned(identity);
        assertThat(PrisonConsumptionContext.current()).isNotSameAs(state);
    }

    @Test
    void unresolvedPublicationPreventsDeletion() {
        state.created.put(row.name(), identity);
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenThrow(new AssertionError("Publication not observed"));

        assertThatThrownBy(() -> new PrisonConsumptionHooks().afterScenario(scenario))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("cleanup failed");
        verify(state.api, never()).deleteOwned(any());
        verify(scenario).attach(org.mockito.ArgumentMatchers.contains("Publication not observed"),
            eq("text/plain"), eq("Prison cleanup failure"));
    }

    @Test
    void updateCannotReplaceTheOriginalIdentity() {
        state.observe();
        state.register(PrisonMessageFixture.create(List.of(row)), List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), new Identity(43, row.name())));

        assertThatThrownBy(state::observe).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Original generated ID");
        assertThat(state.created).containsEntry(row.name(), identity);
        assertThat(state.publicationPending).isTrue();
    }

    @Test
    void cannotOverwriteAnUnresolvedPublication() {
        var originalMessage = state.lastMessage;
        assertThatThrownBy(() -> state.register(PrisonMessageFixture.create(List.of(row)), List.of(row)))
            .isInstanceOf(AssertionError.class).hasMessageContaining("before sending another");
        assertThat(state.lastMessage).isSameAs(originalMessage);
    }

    @Test
    void cleanupDoesNotRestartThePublicationDeadline() {
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenThrow(new AssertionError("First observation failed"))
            .thenReturn(Map.of(row.name(), identity));
        assertThatThrownBy(state::observe).isInstanceOf(AssertionError.class)
            .hasMessage("First observation failed");
        new PrisonConsumptionHooks().afterScenario(scenario);

        var deadlines = ArgumentCaptor.forClass(Long.class);
        verify(state.api, times(2)).awaitPublication(eq(List.of(row)), eq(state.settings), deadlines.capture());
        assertThat(deadlines.getAllValues().get(1)).isEqualTo(deadlines.getAllValues().getFirst());
        verify(state.api).deleteOwned(identity);
    }

    @Test
    void cleanupFailurePreservesTheScenarioFailure() {
        when(scenario.isFailed()).thenReturn(true);
        doThrow(new AssertionError("Delete failed")).when(state.api).deleteOwned(identity);

        assertThatCode(() -> new PrisonConsumptionHooks().afterScenario(scenario)).doesNotThrowAnyException();
        assertThat(PrisonConsumptionContext.current()).isNotSameAs(state);
    }
}
