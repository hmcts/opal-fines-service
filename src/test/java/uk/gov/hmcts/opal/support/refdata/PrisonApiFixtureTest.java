package uk.gov.hmcts.opal.support.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.restassured.RestAssured;
import io.restassured.builder.ResponseBuilder;
import io.restassured.config.RestAssuredConfig;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;

class PrisonApiFixtureTest {
    private static final String NAME = "PO-11091 Test Prison";
    private static final String LIST = "{\"count\":1,\"prisons\":[{\"prison_id\":42,\"name\":\"" + NAME + "\"}]}";
    private static final String ROW = """
        {"prison_id":42,"name":"PO-11091 Test Prison","address_line_1":"New line",
         "address_line_2":null,"address_line_3":null,"address_line_4":null,"address_line_5":null,"postcode":"TE1 1ST"}
        """;
    private static final String ABSENT = """
        {"type":"https://hmcts.gov.uk/problems/entity-not-found","status":404}
        """;
    private final Settings settings = new Settings(Duration.ofMillis(100), Duration.ofMillis(1));
    private RequestSpecification requests;
    private PrisonApiFixture api;
    private final AtomicLong clock = new AtomicLong();

    @BeforeEach
    void setup() {
        clock.set(0);
        requests = mock(RequestSpecification.class);
        when(requests.config(any())).thenReturn(requests);
        when(requests.urlEncodingEnabled(false)).thenReturn(requests);
        api = new PrisonApiFixture("http://localhost", () -> requests, clock::get,
            interval -> clock.addAndGet(interval.toNanos()));
    }

    @Test
    void discoversLongIdByExactName() {
        list(LIST.replace("42", "9223372036854775807"));
        assertThat(api.findByName(NAME)).contains(new Identity(Long.MAX_VALUE, NAME));
    }

    @Test
    void doesNotMatchPartialName() {
        list(LIST);
        assertThat(api.findByName("Test Prison")).isEmpty();
    }

    @Test
    void waitsForChangedAddressUnderSameName() {
        list(LIST);
        when(requests.get("http://localhost/prisons/42"))
            .thenReturn(response(200, ROW.replace("New line", "Old line")), response(200, ROW));
        assertThat(api.awaitRecord(expected(), settings)).isEqualTo(new Identity(42, NAME));
        verify(requests, times(2)).get("http://localhost/prisons/42");
    }

    @Test
    void rejectsDuplicateExactNames() {
        list("{\"count\":2,\"prisons\":[{\"prison_id\":42,\"name\":\"" + NAME
            + "\"},{\"prison_id\":43,\"name\":\"" + NAME + "\"}]}");
        assertThatThrownBy(() -> api.findByName(NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("At most one exact-name prison: " + NAME);
    }

    @ParameterizedTest
    @MethodSource("malformedLists")
    void rejectsMalformedList(String body, String expectedReason) {
        list(body);
        assertThatThrownBy(() -> api.findByName(NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining(expectedReason);
    }

    private static Stream<Arguments> malformedLists() {
        return Stream.of(
            Arguments.of("{\"count\":0,\"prisons\":[{\"prison_id\":42,\"name\":\"x\"}]}",
                "Count matches list size"),
            Arguments.of("{\"count\":\"0\",\"prisons\":[]}", "Numeric prison count"),
            Arguments.of("{\"count\":1,\"prisons\":[{}]}", "Numeric long prison ID"),
            Arguments.of("{\"count\":1,\"prisons\":[{\"prison_id\":\"42\",\"name\":\"x\"}]}",
                "Numeric long prison ID"),
            Arguments.of("{\"count\":1,\"prisons\":[{\"prison_id\":9223372036854775808,\"name\":\"x\"}]}",
                "Numeric long prison ID"),
            Arguments.of("{\"count\":1,\"prisons\":[{\"prison_id\":42,\"name\":null}]}",
                "Textual prison name"),
            Arguments.of("null", "Prison API JSON object"),
            Arguments.of("[]", "Prison API JSON object"),
            Arguments.of("{bad", "Cannot parse prison API response")
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {202, 401, 403, 404, 500})
    void listFailsImmediatelyOnUnexpectedStatus(int status) {
        when(requests.get("http://localhost/prisons")).thenReturn(response(status, LIST));
        assertThatThrownBy(() -> api.awaitRecord(expected(), settings)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Production prison list status")
            .hasMessageContaining("200")
            .hasMessageContaining(String.valueOf(status));
        verify(requests).get("http://localhost/prisons");
    }

    @ParameterizedTest
    @MethodSource("malformedSingleBodies")
    void rejectsWrongIdentityAndMalformedSingleBody(String body, String expectedReason) {
        single(200, body);
        assertThatThrownBy(() -> api.findOwned(42, NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining(expectedReason);
    }

    private static Stream<Arguments> malformedSingleBodies() {
        return Stream.of(
            Arguments.of("{\"prison_id\":43,\"name\":\"PO-11091 Test Prison\"}",
                "Exact requested ID and owned name"),
            Arguments.of("{\"prison_id\":42,\"name\":\"Other prison\"}",
                "Exact requested ID and owned name"),
            Arguments.of("{\"prison_id\":\"42\",\"name\":\"x\"}", "Numeric long prison ID"),
            Arguments.of("{\"prison_id\":42.5,\"name\":\"x\"}", "Numeric long prison ID"),
            Arguments.of("null", "Prison API JSON object"),
            Arguments.of("[]", "Prison API JSON object"),
            Arguments.of("{}", "Numeric long prison ID"),
            Arguments.of("{bad", "Cannot parse prison API response")
        );
    }

    @Test
    void acceptsOnlyGenuineEntityAbsence() {
        single(404, ABSENT);
        assertThat(api.findOwned(42, NAME)).isEmpty();
        single(404, ABSENT.replace("entity-not-found", "feature-disabled"));
        assertThatThrownBy(() -> api.findOwned(42, NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Genuine entity absence");
        single(404, ABSENT.replace("404", "\"404\""));
        assertThatThrownBy(() -> api.findOwned(42, NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Numeric problem status");
    }

    @ParameterizedTest
    @ValueSource(ints = {202, 401, 403, 500})
    void singleRejectsUnexpectedStatus(int status) {
        single(status, ROW);
        assertThatThrownBy(() -> api.findOwned(42, NAME)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Production single-prison status for 42")
            .hasMessageContaining("200")
            .hasMessageContaining("404")
            .hasMessageContaining(String.valueOf(status));
    }

    @Test
    void ownershipSurvivesUnrelatedMalformedOptionalField() {
        list(LIST);
        single(200, ROW.replace("\"address_line_2\":null", "\"address_line_2\":42"));
        assertThat(api.awaitRecord(expected(), settings)).isEqualTo(new Identity(42, NAME));
        assertThatThrownBy(() -> api.assertRow(new Identity(42, NAME), expected()))
            .isInstanceOf(AssertionError.class).hasMessageContaining("Text or null: address_line_2");
    }

    @Test
    void acceptsNullOrAbsentOptionalFieldsButNeverMissingExpectedValues() {
        single(200, ROW);
        assertThatCode(() -> api.assertRow(new Identity(42, NAME), expected())).doesNotThrowAnyException();
        single(200, ROW.replace("\"address_line_2\":null,", ""));
        assertThatCode(() -> api.assertRow(new Identity(42, NAME), expected())).doesNotThrowAnyException();
        single(200, ROW.replace("\"postcode\":\"TE1 1ST\"", "\"postcode\":null"));
        assertThatThrownBy(() -> api.assertRow(new Identity(42, NAME), expected()))
            .isInstanceOf(AssertionError.class).hasMessageContaining("Production prison full row");
        single(200, ROW.replace(",\"postcode\":\"TE1 1ST\"", ""));
        assertThatThrownBy(() -> api.assertRow(new Identity(42, NAME), expected()))
            .isInstanceOf(AssertionError.class).hasMessageContaining("Production prison full row");
    }

    @Test
    void encodesBusinessKeyAsOnePathSegment() {
        List<String> uris = new ArrayList<>();
        var liveBoundary = new PrisonApiFixture("http://localhost:4550", () -> RestAssured.given().filter(
            (request, specification, context) -> {
                uris.add(request.getURI());
                if (request.getMethod().equals("DELETE")) {
                    return response(204, "");
                }
                boolean deleted = uris.stream().anyMatch(uri -> uri.contains("testing-support"));
                return request.getURI().endsWith("/prisons/42")
                    ? response(deleted ? 404 : 200, deleted ? ABSENT : ROW)
                    : response(200, deleted ? "{\"count\":0,\"prisons\":[]}" : LIST);
            }));
        liveBoundary.deleteOwned(new Identity(42, NAME));
        assertThat(uris).contains("http://localhost:4550/testing-support/ref-data/Prison/PO-11091%20Test%20Prison");
        assertThat(uris).noneMatch(uri -> uri.contains("%2520") || uri.contains("+"));
        assertThat(uris.subList(uris.size() - 2, uris.size()))
            .containsExactly("http://localhost:4550/prisons/42", "http://localhost:4550/prisons");
    }

    @Test
    void refusesDeleteWhenIdOrNameOwnershipChanges() {
        single(200, ROW.replace("Test Prison", "Foreign Prison"));
        assertThatThrownBy(() -> api.deleteOwned(new Identity(42, NAME))).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Exact requested ID and owned name");
        verify(requests, never()).delete(anyString());
    }

    @Test
    void requiresBothAbsenceChecksAfterDelete() {
        list(LIST);
        when(requests.get("http://localhost/prisons/42"))
            .thenReturn(response(200, ROW), response(404, ABSENT));
        when(requests.delete("http://localhost/testing-support/ref-data/Prison/PO-11091%20Test%20Prison"))
            .thenReturn(response(204, ""));
        assertThatThrownBy(() -> api.deleteOwned(new Identity(42, NAME))).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Exact-name absence after DELETE 204");
        verify(requests).delete("http://localhost/testing-support/ref-data/Prison/PO-11091%20Test%20Prison");
    }

    @Test
    void pollingConsumesOneDeadlineAcrossBatchAndCapsTransport() {
        when(requests.get("http://localhost/prisons")).thenAnswer(invocation -> {
            clock.addAndGet(Duration.ofMillis(10).toNanos());
            return response(200, "{\"count\":0,\"prisons\":[]}");
        });
        var shortSettings = new Settings(Duration.ofMillis(60), Duration.ofSeconds(3));
        assertThatThrownBy(() -> api.awaitPublication(
            List.of(expected(), PrisonMessageFixture.baseline("Second prison")), shortSettings))
            .isInstanceOf(AssertionError.class)
            .hasMessage("Prison publication markers not observed for "
                + "[PO-11091 Test Prison, Second prison]; observed {}");
        assertThat(clock.get()).as("Batch transport and capped pause share one deadline")
            .isEqualTo(shortSettings.processingTimeout().toNanos());
        verify(requests, times(2)).get("http://localhost/prisons");
        var configs = ArgumentCaptor.forClass(RestAssuredConfig.class);
        verify(requests, atLeastOnce()).config(configs.capture());
        assertThat(configs.getAllValues()).isNotEmpty();
        configs.getAllValues().forEach(configured -> {
            assertThat(configured.getHttpClientConfig().readTimeout().toMillis()).isBetween(1L, 20L);
            assertThat(configured.getHttpClientConfig().connectTimeout().toMillis()).isBetween(1L, 20L);
            assertThat(configured.getHttpClientConfig().connectionRequestTimeout().toMillis()).isBetween(1L, 20L);
            assertThat(configured.getLogConfig().blacklistedHeaders()).contains("Authorization");
        });
    }

    @Test
    void retriesGenuineAbsenceUntilPublicationAppears() {
        when(requests.get("http://localhost/prisons"))
            .thenReturn(response(200, "{\"count\":0,\"prisons\":[]}"), response(200, LIST));
        when(requests.get("http://localhost/prisons/42"))
            .thenReturn(response(404, ABSENT), response(200, ROW));
        assertThat(api.awaitRecord(expected(), settings)).isEqualTo(new Identity(42, NAME));
        verify(requests, times(2)).get("http://localhost/prisons/42");
    }

    @Test
    void malformedPublicationMarkerFailsImmediately() {
        list(LIST);
        single(200, ROW.replace("\"address_line_1\":\"New line\"", "\"address_line_1\":null"));
        assertThatThrownBy(() -> api.awaitRecord(expected(), settings)).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Textual publication line-1 marker");
        verify(requests).get("http://localhost/prisons/42");
    }

    @Test
    void deleteRejectsDisabledRouteAsAbsence() {
        list(LIST);
        when(requests.get("http://localhost/prisons/42"))
            .thenReturn(response(200, ROW), response(404, ABSENT.replace("entity-not-found", "feature-disabled")));
        when(requests.delete("http://localhost/testing-support/ref-data/Prison/PO-11091%20Test%20Prison"))
            .thenReturn(response(204, ""));
        assertThatThrownBy(() -> api.deleteOwned(new Identity(42, NAME))).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Genuine entity absence");
        verify(requests).delete("http://localhost/testing-support/ref-data/Prison/PO-11091%20Test%20Prison");
    }

    @Test
    void expiredDeadlineNeverRestartsObservation() {
        assertThatThrownBy(() -> api.awaitPublication(List.of(expected()), settings, clock.get() - 1))
            .isInstanceOf(AssertionError.class)
            .hasMessage("Prison publication markers not observed for [PO-11091 Test Prison]; observed {}");
        verify(requests, never()).get(anyString());
    }

    @Test
    void masksAuthorizationAndBoundsOrdinaryCalls() {
        var request = (FilterableRequestSpecification) PrisonApiFixture.withoutCredentialLogging(RestAssured.given());
        assertThat(request.getConfig().getLogConfig().blacklistedHeaders()).contains("Authorization");
        assertThat(request.getConfig().getHttpClientConfig().readTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(request.getConfig().getHttpClientConfig().connectTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(request.getConfig().getHttpClientConfig().connectionRequestTimeout())
            .isEqualTo(Duration.ofSeconds(10));
    }

    private PrisonMessageFixture.RecordData expected() {
        return PrisonMessageFixture.withOverrides(PrisonMessageFixture.baseline(NAME), Map.of(
            "address_line_1", "New line", "address_line_2", "<null>", "address_line_3", "<null>",
            "address_line_4", "<null>", "address_line_5", "<null>", "postcode", "TE1 1ST"));
    }

    private void list(String body) {
        when(requests.get("http://localhost/prisons")).thenReturn(response(200, body));
    }

    private void single(int status, String body) {
        when(requests.get("http://localhost/prisons/42")).thenReturn(response(status, body));
    }

    private static Response response(int status, String body) {
        return new ResponseBuilder().setStatusCode(status).setContentType("application/json").setBody(body).build();
    }
}
