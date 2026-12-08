package uk.gov.hmcts.opal.support.refdata;

import io.restassured.response.Response;
import java.time.Duration;

/** Stores publication and ownership evidence for one prosecutor-consumption scenario. */
public final class ProsecutorConsumptionContext {
    private static final ThreadLocal<State> CONTEXT = ThreadLocal.withInitial(State::new);

    private ProsecutorConsumptionContext() {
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
        public ProsecutorMessageFixture.Publication publication;
        public ProsecutorApiFixture api;
        public Response publishResponse;
        public String initialName;
        public boolean publicationMayHaveBeenAccepted;
        public boolean observed;

        public Duration processingTimeout() {
            return seconds("PROSECUTOR_PROCESSING_TIMEOUT_SECONDS", 120);
        }

        public Duration pollInterval() {
            return seconds("PROSECUTOR_POLL_INTERVAL_SECONDS", 1);
        }

        private Duration seconds(String environmentVariable, long defaultValue) {
            String configured = System.getenv(environmentVariable);
            long seconds = configured == null ? defaultValue : Long.parseLong(configured);
            if (seconds <= 0) {
                throw new IllegalArgumentException(environmentVariable + " must be positive");
            }
            return Duration.ofSeconds(seconds);
        }
    }
}
