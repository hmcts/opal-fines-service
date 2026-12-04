package uk.gov.hmcts.opal.steps.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import io.restassured.builder.ResponseBuilder;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonApiFixture.Identity;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext;
import uk.gov.hmcts.opal.support.refdata.PrisonConsumptionContext.Settings;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture;
import uk.gov.hmcts.opal.support.refdata.PrisonMessageFixture.RecordData;

class PrisonConsumptionStepDefTest {
    private PrisonConsumptionContext.State state;
    private RequestSpecification requests;
    private PrisonConsumptionStepDef steps;

    @BeforeEach
    void setup() {
        PrisonConsumptionContext.reset();
        state = PrisonConsumptionContext.current();
        state.settings = new Settings(Duration.ofMillis(150), Duration.ofMillis(1));
        state.api = mock(PrisonApiFixture.class);
        requests = mock(RequestSpecification.class);
        when(requests.config(any())).thenReturn(requests);
        when(requests.body(any(Map.class))).thenReturn(requests);
        when(requests.post(anyString())).thenReturn(response(202, ""));
        steps = new PrisonConsumptionStepDef() {
            @Override
            protected RequestSpecification authorisedJsonRequest() {
                return requests;
            }
        };
    }

    @AfterEach
    void clear() {
        PrisonConsumptionContext.clear();
    }

    @Test
    void registersBeforePublicationTransportFailure() {
        steps.loadBatch();
        when(requests.post(anyString())).thenAnswer(invocation -> {
            assertThat(state.pending).containsKey(state.lastMessage.id());
            assertThat(state.pending.get(state.lastMessage.id())).hasSize(2);
            throw new IllegalStateException("Ambiguous transport failure");
        });

        assertThatThrownBy(steps::publish).isInstanceOf(IllegalStateException.class)
            .hasMessage("Ambiguous transport failure");

        assertThat(state.pending).containsKey(state.lastMessage.id());
        assertThat(state.lastResponse).isNull();
        verify(state.api, never()).deleteOwned(any());
    }

    @Test
    void updateRetainsNameAndId() {
        RecordData before = observedBaseline();
        final long originalId = state.created.get(before.name()).id();

        steps.publishChanges(amendment());

        assertThat(state.expected.keySet()).containsExactly(before.name());
        assertThat(state.expected.get(before.name()).address().line1()).isEqualTo("Updated " + state.runId);
        assertThat(state.observed.get(before.name()).id()).isEqualTo(originalId);
        assertThat(state.pending).containsKey(state.lastMessage.id());
        RecordData changed = state.expected.get(before.name());
        assertThat(changed.address().line2()).isEqualTo(before.address().line2());
        assertThat(changed.address().line3()).isEqualTo(before.address().line3());
        assertThat(changed.address().postcode()).isEqualTo(before.address().postcode());
        assertThat(changed.address().line4()).isEqualTo("Changed County");
        assertThat(changed.address().line5()).isEqualTo("Changed Region");
        assertThat(state.lastResponse.statusCode()).isEqualTo(202);
        when(state.api.awaitPublication(eq(List.of(changed)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(before.name(), new Identity(originalId, before.name())));
        when(state.api.findByName(before.name())).thenReturn(Optional.of(new Identity(originalId,
            before.name())));

        steps.assertExpectedRows();
        steps.assertStableIdentity();

        verify(state.api).assertRow(new Identity(originalId, before.name()), changed);
        assertThat(state.pending).isEmpty();
    }

    @Test
    void oldAddressCannotSatisfyUpdate() throws JsonProcessingException {
        RecordData before = observedBaseline();
        String previous = row(before);
        String list = new ObjectMapper().writeValueAsString(Map.of("count", 1,
            "prisons", List.of(Map.of("prison_id", 42, "name", before.name()))));
        when(requests.get(anyString())).thenAnswer(invocation -> response(200,
            invocation.getArgument(0, String.class).endsWith("/prisons") ? list : previous));
        steps.publishChanges(amendment());
        state.api = new PrisonApiFixture("http://localhost", () -> requests);

        assertThatThrownBy(steps::assertExpectedRows).isInstanceOf(AssertionError.class);

        assertThat(state.pending).containsKey(state.lastMessage.id());
        verify(requests, atLeastOnce()).get("http://localhost/prisons/42");
        assertThat(state.created.get(before.name()).id()).isEqualTo(42);
        assertThat(state.expected.get(before.name()).address().line1()).isEqualTo("Updated " + state.runId);
    }

    @Test
    void repeatedBatchPreservesNamesAndIdsAndUsesFreshPublicationMarkers() {
        steps.loadBatch();
        List<RecordData> before = List.copyOf(state.expected.values());
        Map<String, Identity> identities = Map.of(before.getFirst().name(), new Identity(42, before.getFirst().name()),
            before.getLast().name(), new Identity(43, before.getLast().name()));
        when(state.api.awaitPublication(any(), eq(state.settings), anyLong())).thenReturn(identities);
        steps.publish();
        steps.assertExpectedRows();
        var originalMessageId = state.lastMessage.id();
        identities.forEach((name, identity) -> when(state.api.findByName(name)).thenReturn(Optional.of(identity)));

        steps.republishBatch();

        assertThat(state.lastMessage.id()).isNotEqualTo(originalMessageId);
        assertThat(state.expected.keySet()).containsExactlyElementsOf(before.stream().map(RecordData::name).toList());
        assertThat(state.created).containsExactlyInAnyOrderEntriesOf(identities);
        for (RecordData original : before) {
            RecordData changed = state.expected.get(original.name());
            assertThat(changed.address().line1()).isEqualTo("Republished " + state.runId);
            assertThat(changed.address().line1()).isNotEqualTo(original.address().line1());
            assertThat(changed.address().line4()).isEqualTo(original.address().line4());
            assertThat(changed.address().postcode()).isEqualTo(original.address().postcode());
        }
        assertThat(state.pending).containsKey(state.lastMessage.id());
        steps.assertExpectedRows();
        steps.assertStableIdentities();
        assertThat(state.pending).isEmpty();
        state.expected.forEach((name, row) -> verify(state.api).assertRow(identities.get(name), row));
    }

    @Test
    void schemaRejectedBatchRemainsTrackedUntilEveryNameIsConfirmedAbsent() {
        steps.loadBatch();
        final List<RecordData> rows = List.copyOf(state.expected.values());
        when(requests.post(anyString())).thenReturn(response(400,
            "{\"type\":\"https://hmcts.gov.uk/problems/json-schema-validation\"}"));
        steps.publishWithEmptyAddressType();
        steps.assertRejected();
        assertThat(state.pending).containsKey(state.lastMessage.id());
        when(state.api.findByName(rows.getLast().name()))
            .thenReturn(Optional.of(new Identity(43, rows.getLast().name())));

        assertThatThrownBy(steps::assertNoPublishedRows).isInstanceOf(AssertionError.class);
        assertThat(state.pending).containsKey(state.lastMessage.id());
        verify(state.api, never()).deleteOwned(any());
        when(state.api.findByName(rows.getLast().name())).thenReturn(Optional.empty());

        steps.assertNoPublishedRows();
        assertThat(state.pending).isEmpty();
        assertThat(state.created).isEmpty();
    }

    @Test
    void unexpectedAcceptanceOfInvalidBatchRemainsPending() {
        steps.loadBatch();
        steps.publishWithEmptyAddressType();

        assertThatThrownBy(steps::assertRejected).isInstanceOf(AssertionError.class);
        assertThat(state.pending).containsKey(state.lastMessage.id());
        verify(state.api, never()).deleteOwned(any());
    }

    @Test
    void unrelatedBadRequestDoesNotConfirmSchemaRejection() {
        steps.loadBatch();
        when(requests.post(anyString())).thenReturn(response(400,
            "{\"type\":\"https://hmcts.gov.uk/problems/other\"}"));
        steps.publishWithEmptyAddressType();

        assertThatThrownBy(steps::assertNoPublishedRows).isInstanceOf(AssertionError.class);
        assertThat(state.pending).containsKey(state.lastMessage.id());
        verify(state.api, never()).deleteOwned(any());
    }

    private RecordData observedBaseline() {
        RecordData before = PrisonMessageFixture.baseline(state.name("A"));
        var message = PrisonMessageFixture.create(List.of(before));
        state.register(message, List.of(before));
        when(state.api.awaitPublication(eq(List.of(before)), eq(state.settings), anyLong()))
            .thenReturn(Map.of(before.name(), new Identity(42, before.name())));
        state.observe(message.id());
        return before;
    }

    private static DataTable amendment() {
        return table("address_line_1", "Updated <runId>", "address_line_4", "Changed County",
            "address_line_5", "Changed Region");
    }

    private static DataTable table(String... pairs) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("field", "value"));
        for (int index = 0; index < pairs.length; index += 2) {
            rows.add(List.of(pairs[index], pairs[index + 1]));
        }
        return DataTable.create(rows,
            new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.UK)));
    }

    private static String row(RecordData record) throws JsonProcessingException {
        var address = record.address();
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("prison_id", 42);
        fields.put("name", record.name());
        fields.put("address_line_1", address.line1());
        fields.put("address_line_2", address.line2());
        fields.put("address_line_3", address.line3());
        fields.put("address_line_4", address.line4());
        fields.put("address_line_5", address.line5());
        fields.put("postcode", address.postcode());
        return new ObjectMapper().writeValueAsString(fields);
    }

    private static Response response(int status, String body) {
        return new ResponseBuilder().setStatusCode(status).setContentType("application/json").setBody(body).build();
    }
}
