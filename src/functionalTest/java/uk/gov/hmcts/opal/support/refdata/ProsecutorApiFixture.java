package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.serenitybdd.core.Serenity;

/** Reads the prosecutor GET API and safely removes only the record created by this scenario. */
public class ProsecutorApiFixture {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private final String baseUrl;
    private final Supplier<RequestSpecification> requests;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProsecutorApiFixture(String baseUrl, Supplier<RequestSpecification> requests) {
        this.baseUrl = baseUrl;
        this.requests = requests;
    }

    public Optional<JsonNode> find(String prosecutorCode) {
        return find(prosecutorCode, REQUEST_TIMEOUT);
    }

    private Optional<JsonNode> find(String prosecutorCode, Duration requestTimeout) {
        Response response = withoutCredentialLogging(requests.get(), requestTimeout)
            .get(baseUrl + "/prosecutors/" + prosecutorCode);
        Serenity.recordReportData().withTitle("Prosecutor " + prosecutorCode + " GET response")
            .andContents("HTTP " + response.statusCode() + ": " + response.asString());
        assertThat(response.statusCode()).as("GET prosecutor %s", prosecutorCode).isIn(200, 404);
        try {
            JsonNode body = objectMapper.readTree(response.asString());
            if (response.statusCode() == 404) {
                assertThat(body.path("type").asText())
                    .as("404 must mean prosecutor entity not found, not a disabled route")
                    .isEqualTo("https://hmcts.gov.uk/problems/entity-not-found");
                assertThat(body.path("status").asInt()).isEqualTo(404);
                return Optional.empty();
            }
            return Optional.of(body);
        } catch (JsonProcessingException exception) {
            throw new AssertionError("Cannot parse prosecutor GET response", exception);
        }
    }

    /** Allocate an absent three-character numeric business key matching the publication fixture. */
    public String allocate() {
        int limit = 1_000;
        int start = ThreadLocalRandom.current().nextInt(1, limit);
        for (int offset = 0; offset < limit - 1; offset++) {
            String code = String.format("%03d", 1 + (start - 1 + offset) % (limit - 1));
            if (find(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("No absent three-digit prosecutor code available; "
            + "use serial functional execution");
    }

    public JsonNode await(String prosecutorCode, Duration timeout, Duration pollInterval) {
        return await(prosecutorCode, null, timeout, pollInterval);
    }

    public JsonNode await(String prosecutorCode, String expectedName, Duration timeout, Duration pollInterval) {
        long deadline = System.nanoTime() + timeout.toNanos();
        Optional<JsonNode> actual = Optional.empty();
        long remaining = deadline - System.nanoTime();
        while (remaining > 0) {
            actual = find(prosecutorCode, Duration.ofNanos(remaining));
            if (actual.filter(response -> hasExpectedFields(response, prosecutorCode)
                && (expectedName == null || expectedName.equals(response.path("name").asText()))).isPresent()) {
                return actual.get();
            }
            remaining = deadline - System.nanoTime();
            if (remaining > 0) {
                pause(Duration.ofNanos(Math.min(pollInterval.toNanos(), remaining)));
            }
            remaining = deadline - System.nanoTime();
        }
        throw new AssertionError("Prosecutor code and details were not observed for code " + prosecutorCode
            + (expectedName == null ? "" : " and name " + expectedName)
            + "; last GET " + actual);
    }

    private boolean hasExpectedFields(JsonNode response, String prosecutorCode) {
        return prosecutorCode.equals(response.path("prosecutor_code").asText())
            && hasText(response, "name")
            && hasText(response, "address_line_1")
            && hasText(response, "address_line_2")
            && hasText(response, "postcode");
    }

    private boolean hasText(JsonNode response, String field) {
        JsonNode value = response.path(field);
        return value.isTextual() && !value.asText().isBlank();
    }

    public int countByCode(String prosecutorCode) {
        Response response = withoutCredentialLogging(requests.get()).get(baseUrl + "/prosecutors");
        assertThat(response.statusCode()).as("Get prosecutors").isEqualTo(200);
        try {
            JsonNode records = objectMapper.readTree(response.asString()).path("ref_data");
            assertThat(records.isArray()).as("Prosecutor search must return ref_data").isTrue();
            int matchingRecords = 0;
            for (JsonNode record : records) {
                if (prosecutorCode.equals(record.path("prosecutor_code").asText())) {
                    matchingRecords++;
                }
            }
            return matchingRecords;
        } catch (JsonProcessingException exception) {
            throw new AssertionError("Cannot parse prosecutor search response", exception);
        }
    }

    public void deleteOwned(String prosecutorCode, String... expectedNames) {
        Optional<JsonNode> actual = find(prosecutorCode);
        if (actual.isEmpty()) {
            return;
        }
        assertThat(List.of(expectedNames))
            .as("Delete only the prosecutor record created by this scenario")
            .contains(actual.get().path("name").asText());
        Response response = withoutCredentialLogging(requests.get())
            .delete(baseUrl + "/testing-support/ref-data/Prosecutor/" + prosecutorCode);
        assertThat(response.statusCode()).as("Delete owned prosecutor %s", prosecutorCode).isEqualTo(204);
        assertThat(find(prosecutorCode)).as("Owned prosecutor should be absent after cleanup").isEmpty();
    }

    private static void pause(Duration interval) {
        try {
            Thread.sleep(interval);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for prosecutor publication", exception);
        }
    }
}
