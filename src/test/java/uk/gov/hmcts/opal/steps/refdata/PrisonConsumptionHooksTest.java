package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

class PrisonConsumptionHooksTest {
    private PrisonConsumptionContext.State state;
    private RecordData row;
    private Identity identity;
    private Scenario scenario;

    @BeforeEach
    void setup() {
        PrisonConsumptionContext.reset();
        state = PrisonConsumptionContext.current();
        state.settings = new Settings(Duration.ofMillis(100), Duration.ofMillis(1));
        state.api = mock(PrisonApiFixture.class);
        row = PrisonMessageFixture.baseline("PO-11091 Test Prison");
        identity = new Identity(42, row.name());
        scenario = mock(Scenario.class);
    }

    @AfterEach
    void clear() {
        PrisonConsumptionContext.clear();
    }

    @Test
    void retainsNamesWhilePublicationUnresolved() {
        var message = PrisonMessageFixture.create(List.of(row));
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenThrow(new AssertionError("publication marker not observed"));
        assertThatThrownBy(() -> state.observe(message.id()))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("Prison run ")
            .hasMessageContaining(message.id().toString())
            .hasMessageContaining(row.name())
            .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(AssertionError.class)
                .hasMessageContaining("publication marker not observed"));
        assertThat(state.pending).containsKey(message.id());
        assertThat(state.expected).containsEntry(row.name(), row);
        verify(state.api, never()).deleteOwned(any());
    }

    @Test
    void resolvesAllBatchRecordsBeforeAnyDelete() {
        var second = PrisonMessageFixture.baseline(state.name("Second"));
        var secondIdentity = new Identity(43, second.name());
        var first = PrisonMessageFixture.create(List.of(row, second));
        state.register(first, List.of(row, second));
        var changed = PrisonMessageFixture.withOverrides(row, Map.of("address_line_1", "Changed line"));
        var update = PrisonMessageFixture.create(List.of(changed));
        state.register(update, List.of(changed));
        when(state.api.awaitPublication(eq(List.of(row, second)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), identity, second.name(), secondIdentity));
        when(state.api.awaitPublication(eq(List.of(changed)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), identity));

        new PrisonConsumptionHooks().afterScenario(scenario);

        var order = inOrder(state.api);
        order.verify(state.api).awaitPublication(eq(List.of(row, second)), eq(state.settings), anyLong());
        order.verify(state.api).awaitPublication(eq(List.of(changed)), eq(state.settings), anyLong());
        order.verify(state.api).deleteOwned(identity);
        order.verify(state.api).deleteOwned(secondIdentity);
        assertThat(state.pending).isEmpty();
        assertThat(PrisonConsumptionContext.current()).isNotSameAs(state);
    }

    @Test
    void cleansOwnedRecordAfterUnrelatedContractFailure() {
        var message = PrisonMessageFixture.create(List.of(row));
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), identity));
        state.observe(message.id());
        doThrow(new AssertionError("Malformed optional address field")).when(state.api).assertRow(identity, row);
        assertThatThrownBy(() -> state.api.assertRow(identity, row))
            .isInstanceOf(AssertionError.class).hasMessage("Malformed optional address field");
        when(scenario.isFailed()).thenReturn(true);

        new PrisonConsumptionHooks().afterScenario(scenario);

        verify(state.api).deleteOwned(identity);
        assertThat(state.created).containsEntry(row.name(), identity);
    }

    @Test
    void preservesPrimaryFailureAndReportsCleanupFailure() {
        state.created.put(row.name(), identity);
        state.observed.put(row.name(), identity);
        doThrow(new AssertionError("Delete failed")).when(state.api).deleteOwned(identity);
        when(scenario.isFailed()).thenReturn(true);
        assertThatCode(() -> new PrisonConsumptionHooks().afterScenario(scenario)).doesNotThrowAnyException();
        verify(scenario).attach(contains("Delete failed"), eq("text/plain"), contains("cleanup"));
        assertThat(PrisonConsumptionContext.current()).isNotSameAs(state);
    }

    @Test
    void cleanupFailureFailsOtherwiseSuccessfulScenario() {
        state.created.put(row.name(), identity);
        state.observed.put(row.name(), identity);
        doThrow(new AssertionError("Delete failed")).when(state.api).deleteOwned(identity);
        assertThatThrownBy(() -> new PrisonConsumptionHooks().afterScenario(scenario))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Prison cleanup failed; affected names retained")
            .satisfies(failure -> {
                assertThat(failure.getSuppressed()).hasSize(1);
                assertThat(failure.getSuppressed()[0]).isInstanceOf(AssertionError.class).hasMessage("Delete failed");
            });
    }

    @Test
    void unresolvedPublicationPreventsEveryDeleteAndReportsNamesAndUuid() {
        state.created.put(row.name(), identity);
        var message = PrisonMessageFixture.create(List.of(row));
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenThrow(new AssertionError("publication timeout"));
        assertThatThrownBy(() -> new PrisonConsumptionHooks().afterScenario(scenario))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Prison cleanup failed; affected names retained")
            .satisfies(failure -> {
                assertThat(failure.getSuppressed()).hasSize(1);
                assertThat(failure.getSuppressed()[0]).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Prison run ")
                    .hasMessageContaining(message.id().toString())
                    .hasMessageContaining(row.name())
                    .satisfies(observation -> assertThat(observation.getCause()).isInstanceOf(AssertionError.class)
                        .hasMessage("publication timeout"));
            });
        verify(state.api, never()).deleteOwned(any());
        verify(scenario).log(contains(message.id().toString()));
        verify(scenario).log(contains(row.name()));
        assertThat(state.pending).containsKey(message.id());
    }

    @Test
    void reusesOriginalAbsoluteDeadlineAfterAmbiguousTransportOutcome() {
        var message = PrisonMessageFixture.create(List.of(row));
        final long registeredAfter = System.nanoTime() + state.settings.processingTimeout().toNanos();
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenThrow(new AssertionError("not yet observed"));
        assertThatThrownBy(() -> state.observe(message.id()))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("Prison run ")
            .hasMessageContaining(message.id().toString())
            .hasMessageContaining(row.name())
            .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(AssertionError.class)
                .hasMessageContaining("not yet observed"));
        when(scenario.isFailed()).thenReturn(true);
        new PrisonConsumptionHooks().afterScenario(scenario);
        var deadlines = ArgumentCaptor.forClass(Long.class);
        verify(state.api, times(2))
            .awaitPublication(eq(List.of(row)), eq(state.settings), deadlines.capture());
        assertThat(deadlines.getAllValues().get(0)).isEqualTo(deadlines.getAllValues().get(1))
            .isGreaterThanOrEqualTo(registeredAfter);
    }

    @Test
    void keepsFirstObservedIdWhenLaterObservationChanges() {
        var message = PrisonMessageFixture.create(List.of(row));
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), identity));
        state.observe(message.id());
        var update = PrisonMessageFixture.create(List.of(row));
        state.register(update, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(row.name(), new Identity(43, row.name())));
        assertThatThrownBy(() -> state.observe(update.id()))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("Prison run ")
            .hasMessageContaining(update.id().toString())
            .hasMessageContaining(row.name())
            .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(AssertionError.class)
                .hasMessageContaining("Original generated ID for " + row.name()));
        assertThat(state.created).containsEntry(row.name(), identity);
        assertThat(state.observed).containsEntry(row.name(), new Identity(43, row.name()));
        assertThat(state.pending).containsKey(update.id());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void settingsRequirePositiveFiniteDurations(long milliseconds) {
        assertThatThrownBy(() -> new Settings(Duration.ofMillis(milliseconds), Duration.ofMillis(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Prison processing timeout must be positive");
        assertThatThrownBy(() -> new Settings(Duration.ofMillis(1), Duration.ofMillis(milliseconds)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Prison poll interval must be positive");
    }

    @Test
    void settingsRejectNanosecondOverflow() {
        assertThatThrownBy(() -> new Settings(Duration.ofSeconds(Long.MAX_VALUE), Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Prison processing timeout must fit a finite nanosecond budget")
            .hasCauseInstanceOf(ArithmeticException.class);
    }

    @Test
    void refusesIncompleteOwnershipResult() {
        var message = PrisonMessageFixture.create(List.of(row));
        state.register(message, List.of(row));
        when(state.api.awaitPublication(eq(List.of(row)), eq(state.settings), anyLong())).thenReturn(Map.of());
        assertThatThrownBy(() -> state.observe(message.id()))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("Prison run ")
            .hasMessageContaining(message.id().toString())
            .hasMessageContaining(row.name())
            .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(AssertionError.class)
                .hasMessageContaining("All and only the publication names"));
        assertThat(state.pending).containsKey(message.id());
        verify(state.api, never()).deleteOwned(any());
    }
}
