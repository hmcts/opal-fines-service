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

/** Reads Results APIs and deletes only a result owned by this functional scenario. */
public class ResultApiFixture {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private final String baseUrl;
    private final Supplier<RequestSpecification> requests;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ResultApiFixture(String baseUrl, Supplier<RequestSpecification> requests) {
        this.baseUrl = baseUrl;
        this.requests = requests;
    }

    public Optional<JsonNode> find(String resultCode) {
        return find(resultCode, REQUEST_TIMEOUT);
    }

    private Optional<JsonNode> find(String resultCode, Duration timeout) {
        Response response = withoutCredentialLogging(requests.get(), timeout)
            .get(baseUrl + "/results/" + resultCode);
        Serenity.recordReportData().withTitle("Result " + resultCode + " GET response")
            .andContents("HTTP " + response.statusCode() + ": " + response.asString());
        assertThat(response.statusCode()).as("GET result %s", resultCode).isIn(200, 404);
        try {
            JsonNode body = objectMapper.readTree(response.asString());
            if (response.statusCode() == 404) {
                assertThat(body.path("type").asText())
                    .as("404 must mean result entity not found, not a disabled route")
                    .isEqualTo("https://hmcts.gov.uk/problems/entity-not-found");
                assertThat(body.path("status").asInt()).isEqualTo(404);
                return Optional.empty();
            }
            return Optional.of(body);
        } catch (JsonProcessingException exception) {
            throw new AssertionError("Cannot parse Result GET response", exception);
        }
    }

    public String allocate() {
        String characters = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int attempt = 0; attempt < 100; attempt++) {
            StringBuilder code = new StringBuilder("WDN");
            for (int index = 0; index < 3; index++) {
                code.append(characters.charAt(ThreadLocalRandom.current().nextInt(characters.length())));
            }
            String resultCode = code.toString();
            if (!"WDN1T1".equals(resultCode) && find(resultCode).isEmpty()) {
                return resultCode;
            }
        }
        throw new IllegalStateException("Could not allocate an absent six-character Result code");
    }

    public JsonNode await(String resultCode, String expectedTitle, Duration timeout, Duration pollInterval) {
        long deadline = System.nanoTime() + timeout.toNanos();
        Optional<JsonNode> actual = Optional.empty();
        while (System.nanoTime() < deadline) {
            long remaining = deadline - System.nanoTime();
            actual = find(resultCode, Duration.ofNanos(Math.max(1, remaining)));
            if (actual.filter(response -> resultCode.equals(response.path("result_id").asText())
                && expectedTitle.equals(response.path("result_title").asText())).isPresent()) {
                return actual.get();
            }
            remaining = deadline - System.nanoTime();
            if (remaining > 0) {
                pause(Duration.ofNanos(Math.min(pollInterval.toNanos(), remaining)));
            }
        }
        throw new AssertionError("Result code and title were not observed for " + resultCode
            + " and title " + expectedTitle + "; last GET " + actual);
    }

    public int countByCode(String resultCode) {
        Response response = withoutCredentialLogging(requests.get())
            .queryParam("result_ids", resultCode)
            .get(baseUrl + "/results");
        assertThat(response.statusCode()).as("Get result list").isEqualTo(200);
        try {
            JsonNode records = objectMapper.readTree(response.asString()).path("refData");
            assertThat(records.isArray()).as("Results search must return refData").isTrue();
            int matches = 0;
            for (JsonNode record : records) {
                if (resultCode.equals(record.path("result_id").asText())) {
                    matches++;
                }
            }
            return matches;
        } catch (JsonProcessingException exception) {
            throw new AssertionError("Cannot parse Results search response", exception);
        }
    }

    public void deleteOwned(String resultCode, String... expectedTitles) {
        Optional<JsonNode> actual = find(resultCode);
        if (actual.isEmpty()) {
            return;
        }
        assertThat(List.of(expectedTitles)).as("Delete only the Result record created by this scenario")
            .contains(actual.get().path("result_title").asText());
        Response response = withoutCredentialLogging(requests.get())
            .delete(baseUrl + "/testing-support/ref-data/Result/" + resultCode);
        assertThat(response.statusCode()).as("Delete owned Result %s", resultCode).isEqualTo(204);
        assertThat(find(resultCode)).as("Owned Result should be absent after cleanup").isEmpty();
    }

    private static void pause(Duration interval) {
        try {
            Thread.sleep(interval);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Result publication", exception);
        }
    }
}
