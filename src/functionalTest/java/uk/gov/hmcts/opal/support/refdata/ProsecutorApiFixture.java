package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.opal.support.refdata.LjaApiFixture.withoutCredentialLogging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import net.serenitybdd.core.Serenity;

/** Reads the prosecutor GET API and safely removes only the record created by this scenario. */
public class ProsecutorApiFixture {
    private final String baseUrl;
    private final Supplier<RequestSpecification> requests;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProsecutorApiFixture(String baseUrl, Supplier<RequestSpecification> requests) {
        this.baseUrl = baseUrl;
        this.requests = requests;
    }

    public Optional<JsonNode> find(String prosecutorCode) {
        Response response = withoutCredentialLogging(requests.get())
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

    public JsonNode await(String prosecutorCode, String expectedName, Duration timeout, Duration pollInterval) {
        long deadline = System.nanoTime() + timeout.toNanos();
        Optional<JsonNode> actual = Optional.empty();
        while (System.nanoTime() < deadline) {
            actual = find(prosecutorCode);
            if (actual.isPresent() && expectedName.equals(actual.get().path("name").asText())) {
                return actual.get();
            }
            long remaining = deadline - System.nanoTime();
            if (remaining > 0) {
                pause(Duration.ofNanos(Math.min(pollInterval.toNanos(), remaining)));
            }
        }
        throw new AssertionError("Prosecutor publication was not observed for code " + prosecutorCode
            + " and expected name " + expectedName + "; last GET " + actual);
    }

    public void deleteOwned(String prosecutorCode, String expectedName) {
        Optional<JsonNode> actual = find(prosecutorCode);
        if (actual.isEmpty()) {
            return;
        }
        assertThat(actual.get().path("name").asText())
            .as("Delete only the prosecutor record created by this scenario")
            .isEqualTo(expectedName);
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
