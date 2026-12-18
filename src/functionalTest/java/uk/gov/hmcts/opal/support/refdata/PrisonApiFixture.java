package uk.gov.hmcts.opal.support.refdata;

import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.LogConfig.logConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.AddressData;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

/** Observes production APIs and removes only positively identified scenario-owned business keys. */
public class PrisonApiFixture {
    private static final Logger LOGGER = LoggerFactory.getLogger(PrisonApiFixture.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private final String baseUrl;
    private final Supplier<RequestSpecification> requests;
    private final ObjectMapper mapper = new ObjectMapper();
    private final LongSupplier nanoTime;
    private final Consumer<Duration> sleeper;

    public PrisonApiFixture(String baseUrl, Supplier<RequestSpecification> requests) {
        this(baseUrl, requests, System::nanoTime, PrisonApiFixture::pause);
    }

    PrisonApiFixture(String baseUrl, Supplier<RequestSpecification> requests,
                     LongSupplier nanoTime, Consumer<Duration> sleeper) {
        this.baseUrl = baseUrl;
        this.requests = requests;
        this.nanoTime = nanoTime;
        this.sleeper = sleeper;
    }

    public record Identity(long id, String name) {
    }

    public record Row(long id, String name, AddressData address) {
    }

    public Optional<Identity> findByName(String name) {
        return findByName(name, REQUEST_TIMEOUT);
    }

    private Optional<Identity> findByName(String name, Duration remaining) {
        Response response = withoutCredentialLogging(requests.get(), remaining).get(baseUrl + "/prisons");
        assertThat(response.statusCode()).as("Production prison list status").isEqualTo(200);
        JsonNode json = object(response);
        JsonNode rows = json.path("prisons");
        assertThat(rows.isArray()).as("Prison list array").isTrue();
        assertThat(json.path("count").isIntegralNumber() && json.path("count").canConvertToInt())
            .as("Numeric prison count").isTrue();
        assertThat(json.path("count").intValue()).as("Count matches list size").isEqualTo(rows.size());
        var matches = new ArrayList<Identity>();
        rows.forEach(row -> {
            Identity identity = identity(row);
            if (identity.name().equals(name)) {
                matches.add(identity);
            }
        });
        assertThat(matches).as("At most one exact-name prison: %s", name).hasSizeLessThanOrEqualTo(1);
        return matches.stream().findFirst();
    }

    public Optional<Identity> findOwned(long id, String name) {
        return read(id, name, REQUEST_TIMEOUT).map(PrisonApiFixture::identity);
    }

    private Optional<JsonNode> read(long id, String name, Duration remaining) {
        Response response = withoutCredentialLogging(requests.get(), remaining).get(baseUrl + "/prisons/" + id);
        assertThat(response.statusCode()).as("Production single-prison status for %s", id).isIn(200, 404);
        JsonNode json = object(response);
        if (response.statusCode() == 404) {
            assertThat(json.path("type").isTextual()).as("Problem type").isTrue();
            assertThat(json.path("type").textValue()).as("Genuine entity absence")
                .isEqualTo("https://hmcts.gov.uk/problems/entity-not-found");
            assertThat(json.path("status").isIntegralNumber() && json.path("status").canConvertToInt())
                .as("Numeric problem status").isTrue();
            assertThat(json.path("status").intValue()).isEqualTo(404);
            return Optional.empty();
        }
        assertThat(identity(json)).as("Exact requested ID and owned name").isEqualTo(new Identity(id, name));
        return Optional.of(json);
    }

    public void assertRow(Identity identity, RecordData expected) {
        assertThat(identity.name()).as("Expected business key").isEqualTo(expected.name());
        JsonNode json = read(identity.id(), identity.name(), REQUEST_TIMEOUT)
            .orElseThrow(() -> new AssertionError("Expected prison is absent: " + identity));
        AddressData address = new AddressData(text(json, "address_line_1"), text(json, "address_line_2"),
            text(json, "address_line_3"), text(json, "address_line_4"), text(json, "address_line_5"),
            text(json, "postcode"));
        assertThat(new Row(identity.id(), identity.name(), address)).as("Production prison full row")
            .isEqualTo(new Row(identity.id(), expected.name(), expected.address()));
    }

    public Identity awaitRecord(RecordData expected, Settings settings) {
        return awaitPublication(List.of(expected), settings).get(expected.name());
    }

    public Map<String, Identity> awaitPublication(List<RecordData> records, Settings settings) {
        return awaitPublication(records, settings, nanoTime.getAsLong() + settings.processingTimeout().toNanos());
    }

    /** Reuses the deadline established before POST, including ambiguous transport outcomes and cleanup. */
    public Map<String, Identity> awaitPublication(List<RecordData> records, Settings settings, long deadlineNanos) {
        assertThat(records).as("Publication records").isNotEmpty();
        assertThat(records.stream().map(RecordData::name).distinct().count()).as("Unique publication names")
            .isEqualTo(records.size());
        Map<String, Identity> found = new LinkedHashMap<>();
        while (deadlineNanos - nanoTime.getAsLong() > 0) {
            for (RecordData record : records) {
                if (found.containsKey(record.name())) {
                    continue;
                }
                Optional<Identity> candidate = findByName(record.name(), remaining(deadlineNanos));
                if (candidate.isPresent()) {
                    Identity identity = candidate.get();
                    Optional<JsonNode> row = read(identity.id(), identity.name(), remaining(deadlineNanos));
                    if (row.isPresent()) {
                        JsonNode line1 = row.get().path("address_line_1");
                        assertThat(line1.isTextual()).as("Textual publication line-1 marker").isTrue();
                        if (line1.textValue().equals(record.address().line1())) {
                            found.put(record.name(), identity);
                        }
                    }
                }
            }
            if (found.size() == records.size() && deadlineNanos - nanoTime.getAsLong() > 0) {
                return found;
            }
            long remaining = deadlineNanos - nanoTime.getAsLong();
            if (remaining > 0) {
                sleeper.accept(Duration.ofNanos(Math.min(settings.pollInterval().toNanos(), remaining)));
            }
        }
        LOGGER.warn("[Prisons] Publication timed out names={} observed={}",
            records.stream().map(RecordData::name).toList(), found.values());
        throw new AssertionError("Prison publication markers not observed for "
            + records.stream().map(RecordData::name).toList() + "; observed " + found);
    }

    public void deleteOwned(Identity identity) {
        final long started = System.nanoTime();
        Optional<Identity> current = findOwned(identity.id(), identity.name());
        Optional<Identity> named = findByName(identity.name());
        if (current.isEmpty()) {
            assertThat(named).as("No replacement under the owned business key").isEmpty();
            LOGGER.info("[Prisons] Cleanup identity={} already absent; no DELETE needed", identity);
            return;
        }
        assertThat(named).as("Current exact-name identity before deletion").contains(identity);
        String segment = URLEncoder.encode(identity.name(), StandardCharsets.UTF_8).replace("+", "%20");
        Response response = withoutCredentialLogging(requests.get()).urlEncodingEnabled(false)
            .delete(baseUrl + "/testing-support/ref-data/Prison/" + segment);
        LOGGER.info("[Prisons] DELETE identity={} status={}", identity, response.statusCode());
        assertThat(response.statusCode()).as("Delete owned prison %s", identity).isEqualTo(204);
        assertThat(findOwned(identity.id(), identity.name())).as("Genuine ID absence after DELETE 204").isEmpty();
        assertThat(findByName(identity.name())).as("Exact-name absence after DELETE 204").isEmpty();
        LOGGER.info("[Prisons] Cleanup verified identity={} elapsedMs={}", identity,
            (System.nanoTime() - started) / 1_000_000);
    }

    public static RequestSpecification withoutCredentialLogging(RequestSpecification request) {
        return withoutCredentialLogging(request, REQUEST_TIMEOUT);
    }

    private static RequestSpecification withoutCredentialLogging(RequestSpecification request, Duration remaining) {
        // Lease, connect and read share the remaining budget; zero would mean unbounded in Apache HTTP.
        Duration timeout = Duration.ofMillis(Math.max(1, Math.min(10_000, remaining.toMillis() / 3)));
        return request.config(config().logConfig(logConfig().blacklistHeader("Authorization"))
            .httpClient(httpClientConfig().connectTimeout(timeout).readTimeout(timeout)
                .connectionRequestTimeout(timeout)));
    }

    private JsonNode object(Response response) {
        try {
            JsonNode json = mapper.readTree(response.asString());
            assertThat(json != null && json.isObject()).as("Prison API JSON object").isTrue();
            return json;
        } catch (JsonProcessingException exception) {
            throw new AssertionError("Cannot parse prison API response", exception);
        }
    }

    private static Identity identity(JsonNode json) {
        assertThat(json.isObject()).as("Prison identity object").isTrue();
        JsonNode id = json.path("prison_id");
        assertThat(id.isIntegralNumber() && id.canConvertToLong()).as("Numeric long prison ID").isTrue();
        assertThat(json.path("name").isTextual()).as("Textual prison name").isTrue();
        return new Identity(id.longValue(), json.path("name").textValue());
    }

    private static String text(JsonNode json, String field) {
        JsonNode value = json.path(field);
        // Optional schema fields can be null or absent. Non-null expected values are compared strictly below.
        assertThat(value.isTextual() || value.isNull() || value.isMissingNode()).as("Text or null: %s", field).isTrue();
        return value.isTextual() ? value.textValue() : null;
    }

    private Duration remaining(long deadline) {
        long nanos = deadline - nanoTime.getAsLong();
        if (nanos <= 0) {
            throw new AssertionError("Prison publication deadline expired");
        }
        return Duration.ofNanos(nanos);
    }

    private static void pause(Duration interval) {
        try {
            Thread.sleep(interval);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while polling prison publication", exception);
        }
    }
}
