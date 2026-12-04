package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.Message;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

/** Scenario-owned names and immutable original identities; unresolved publications prevent deletion. */
public final class PrisonConsumptionContext {
    private static final ThreadLocal<State> CONTEXT = ThreadLocal.withInitial(State::new);

    private PrisonConsumptionContext() {
    }

    public static State current() {
        return CONTEXT.get();
    }

    public static void reset() {
        CONTEXT.set(new State());
    }

    public static void clear() {
        CONTEXT.remove();
    }

    public static final class State {
        public final String runId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        public final Map<String, RecordData> expected = new LinkedHashMap<>();
        public final Map<String, Identity> created = new LinkedHashMap<>();
        public final Map<String, Identity> observed = new LinkedHashMap<>();
        public final Map<UUID, List<RecordData>> pending = new LinkedHashMap<>();
        private final Map<UUID, Long> deadlines = new LinkedHashMap<>();
        public Message lastMessage;
        public Response lastResponse;
        public PrisonApiFixture api;
        public Settings settings;

        public String name(String alias) {
            return "P11091-" + runId + "-" + alias;
        }

        /** Must run before POST; transport failure never cancels or restarts this publication. */
        public void register(Message message, List<RecordData> records) {
            assertThat(settings).as("Publication settings").isNotNull();
            assertThat(records).as("Publication records").isNotEmpty();
            assertThat(records.stream().map(RecordData::name).distinct().count()).as("Unique publication names")
                .isEqualTo(records.size());
            assertThat(pending).as("Register a publication once").doesNotContainKey(message.id());
            long deadline = System.nanoTime() + settings.processingTimeout().toNanos();
            pending.put(message.id(), List.copyOf(records));
            deadlines.put(message.id(), deadline);
            records.forEach(record -> expected.put(record.name(), record));
            lastMessage = message;
            lastResponse = null;
        }

        /** Establish ownership independently from full-row assertions, using the original monotonic deadline. */
        public void observe(UUID messageId) {
            try {
                List<RecordData> records = pending.get(messageId);
                assertThat(records).as("Registered publication %s", messageId).isNotNull();
                Long deadline = deadlines.get(messageId);
                assertThat(deadline).as("Original publication deadline").isNotNull();
                Map<String, Identity> identities = api.awaitPublication(records, settings, deadline);
                assertThat(identities.keySet()).as("All and only the publication names")
                    .containsExactlyInAnyOrderElementsOf(records.stream().map(RecordData::name).toList());
                records.forEach(record -> {
                    Identity identity = identities.get(record.name());
                    assertThat(identity).as("Observed identity").isNotNull();
                    assertThat(identity.name()).as("Exact observed name").isEqualTo(record.name());
                });
                records.forEach(record -> {
                    Identity identity = identities.get(record.name());
                    created.putIfAbsent(record.name(), identity);
                    observed.put(record.name(), identity);
                });
                identities.values().forEach(this::assertStableIdentity);
                pending.remove(messageId);
                deadlines.remove(messageId);
            } catch (Exception | AssertionError failure) {
                throw new AssertionError(evidence(), failure);
            }
        }

        /** Called only after schema rejection and absence checks for every intended name. */
        public void confirmRejected(UUID messageId) {
            assertThat(lastMessage.id()).as("Current rejected publication").isEqualTo(messageId);
            assertThat(lastResponse.statusCode()).as("Rejected before enqueue").isEqualTo(400);
            assertThat(pending).as("Registered rejected publication").containsKey(messageId);
            pending.remove(messageId);
            deadlines.remove(messageId);
        }

        public void assertStableIdentity(Identity identity) {
            assertThat(identity).as("Observed prison identity").isNotNull();
            assertThat(created.get(identity.name())).as("Original generated ID for %s", identity.name())
                .isEqualTo(identity);
        }

        public String evidence() {
            return "Prison run " + runId + ", publication " + (lastMessage == null ? null : lastMessage.id())
                + ", expected names " + expected.keySet() + ", created " + created + ", observed " + observed
                + ", pending UUIDs/names " + pending.entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue().stream().map(RecordData::name).toList())
                    .toList();
        }
    }

    public record Settings(Duration processingTimeout, Duration pollInterval) {
        public Settings {
            positiveFinite(processingTimeout, "processing timeout");
            positiveFinite(pollInterval, "poll interval");
        }

        public static Settings load() {
            return new Settings(seconds("PRISON_PROCESSING_TIMEOUT_SECONDS", 180),
                seconds("PRISON_POLL_INTERVAL_SECONDS", 1));
        }

        private static Duration seconds(String name, long fallback) {
            String value = System.getenv(name);
            try {
                return Duration.ofSeconds(value == null ? fallback : Long.parseLong(value));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(name + " must be a positive finite number of seconds", exception);
            }
        }

        private static void positiveFinite(Duration duration, String label) {
            if (duration == null || duration.isNegative() || duration.isZero()) {
                throw new IllegalArgumentException("Prison " + label + " must be positive");
            }
            try {
                duration.toNanos();
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException("Prison " + label + " must fit a finite nanosecond budget",
                    exception);
            }
        }
    }
}
