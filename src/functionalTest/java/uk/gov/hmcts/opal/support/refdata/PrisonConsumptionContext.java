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

/** State for one scenario, with at most one publication awaiting consumption. */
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
        public boolean publicationPending;
        private long deadline;
        public Message lastMessage;
        public Response lastResponse;
        public PrisonApiFixture api;
        public Settings settings;

        public String name(String alias) {
            return "P11091-" + runId + "-" + alias;
        }

        /** Register before POST so an ambiguous transport failure still gets safe cleanup. */
        public void register(Message message, List<RecordData> records) {
            assertThat(publicationPending).as("Observe the current publication before sending another").isFalse();
            deadline = System.nanoTime() + settings.processingTimeout().toNanos();
            expected.clear();
            records.forEach(record -> expected.put(record.name(), record));
            lastMessage = message;
            lastResponse = null;
            publicationPending = true;
        }

        /** Resolve the single active publication using its original deadline. */
        public void observe() {
            if (!publicationPending) {
                return;
            }
            var identities = api.awaitPublication(List.copyOf(expected.values()), settings, deadline);
            identities.forEach((name, identity) -> {
                Identity original = created.putIfAbsent(name, identity);
                assertThat(identity).as("Original generated ID for %s", name)
                    .isEqualTo(original == null ? identity : original);
            });
            publicationPending = false;
        }

        public String evidence() {
            return "Prison publication " + (lastMessage == null ? null : lastMessage.id())
                + ", expected names " + expected.keySet() + ", created " + created
                + ", publication pending " + publicationPending;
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
