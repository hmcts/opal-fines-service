package uk.gov.hmcts.opal.workflows.defendantaccount;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FullWriteOffAccountFixtureTest {

    private static final Path FIXTURE = Path.of(
        "src/functionalTest/resources/features/opalMode/manualAccountCreation/draftAccounts/"
            + "accountJson/fullWriteOffAccount.json");
    private static final List<String> EXPECTED_RESULT_ORDER = List.of(
        "FVS", "FO", "FCC", "FVEBD", "FFR", "FCPC", "FCOST", "FCOST", "FCOST",
        "FCOMP", "FCOMP", "FCOMP", "FCOMP", "FO");

    @Test
    void preparesEveryPlannedResultAndCreditorVariant() throws Exception {
        JSONObject request = loadRequest();
        final String original = request.toString();

        JSONObject prepared = FullWriteOffAccountFixture.prepare(
            request, "ABCDEF", OptionalLong.of(101), OptionalLong.of(202));

        JSONArray rows = impositions(prepared);
        List<String> resultIds = new ArrayList<>();
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            resultIds.add(row.getString("result_id"));
            assertEquals(index + 10, row.getInt("amount_imposed"));
            assertEquals(index == 13 ? 23 : 0, row.getInt("amount_paid"));
        }
        assertEquals(EXPECTED_RESULT_ORDER, resultIds);
        assertEquals(101L, rows.getJSONObject(6).getLong("major_creditor_id"));
        assertEquals(101L, rows.getJSONObject(9).getLong("major_creditor_id"));
        assertEquals(202L, rows.getJSONObject(10).getLong("major_creditor_id"));
        assertTrue(rows.getJSONObject(5).isNull("major_creditor_id"));
        assertFalse(rows.getJSONObject(7).getJSONObject("minor_creditor").getBoolean("company_flag"));
        assertTrue(rows.getJSONObject(8).getJSONObject("minor_creditor").getBoolean("company_flag"));
        assertFalse(rows.getJSONObject(11).getJSONObject("minor_creditor").getBoolean("company_flag"));
        assertTrue(rows.getJSONObject(12).getJSONObject("minor_creditor").getBoolean("company_flag"));
        assertEquals("WriteoffABCDEF", surname(prepared));

        JSONObject another = FullWriteOffAccountFixture.prepare(
            request, "UVWXYZ", OptionalLong.of(303), OptionalLong.of(404));
        assertEquals("WriteoffUVWXYZ", surname(another));
        assertEquals(303L, impositions(another).getJSONObject(6).getLong("major_creditor_id"));
        assertEquals(original, request.toString());
    }

    @Test
    void onlyOmitsTheSelectableCpsVariantWhenTheCatalogueCannotSupplyIt() throws Exception {
        JSONObject prepared = FullWriteOffAccountFixture.prepare(
            loadRequest(), "ABCDEF", OptionalLong.of(101), OptionalLong.empty());

        JSONArray rows = impositions(prepared);
        assertEquals(13, rows.length());
        assertEquals("FCPC", rows.getJSONObject(5).getString("result_id"));
        assertEquals(19, rows.getJSONObject(9).getInt("amount_imposed"));
        assertEquals(21, rows.getJSONObject(10).getInt("amount_imposed"));
        assertEquals(23, rows.getJSONObject(12).getInt("amount_paid"));
        assertThrows(IllegalArgumentException.class, () -> FullWriteOffAccountFixture.prepare(
            loadRequest(), "ABCDEF", OptionalLong.empty(), OptionalLong.empty()));
    }

    @Test
    void retriesAnAlreadyClaimedSurnameSuffixAtTheSameTime() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC);
        var values = LongStream.of(3L, 3L, 4L).iterator();
        RandomGenerator entropy = values::nextLong;
        Set<String> used = new HashSet<>();

        String first = FullWriteOffAccountFixture.claimSuffix(clock, entropy, used);
        String second = FullWriteOffAccountFixture.claimSuffix(clock, entropy, used);

        assertTrue(first.matches("[A-Z]{6}"));
        assertTrue(second.matches("[A-Z]{6}"));
        assertNotEquals(first, second);
        assertEquals(Set.of(first, second), used);
    }

    private JSONObject loadRequest() throws Exception {
        return new JSONObject().put("account", new JSONObject(Files.readString(FIXTURE)));
    }

    private static JSONArray impositions(JSONObject request) throws Exception {
        return request.getJSONObject("account").getJSONArray("offences").getJSONObject(0).getJSONArray("impositions");
    }

    private static String surname(JSONObject request) throws Exception {
        return request.getJSONObject("account").getJSONObject("defendant").getString("surname");
    }
}
