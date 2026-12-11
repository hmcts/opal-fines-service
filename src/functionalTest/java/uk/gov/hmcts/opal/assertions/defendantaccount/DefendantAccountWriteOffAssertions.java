package uk.gov.hmcts.opal.assertions.defendantaccount;

import io.restassured.response.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.Imposition;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.MajorCreditor;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.WriteOffSnapshot;
import uk.gov.hmcts.opal.workflows.defendantaccount.DefendantAccountWriteOffFixtureWorkflow.ExpectedImpositions;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class DefendantAccountWriteOffAssertions {

    private DefendantAccountWriteOffAssertions() {
    }

    public static void assertStartingAccount(int businessUnit, WriteOffSnapshot before) {
        assertEquals(businessUnit, before.businessUnit(), "Published account must be in the scenario BU");
        assertEquals("L", before.accountStatus(), "Published account must be live");
        assertTrue(before.accountAmounts().get("account_balance").signum() != 0,
            "Published account must have an outstanding balance");
        assertTrue(before.impositions().values().stream().anyMatch(row -> row.balance().signum() != 0),
            "Published account must contain an outstanding imposition");
    }

    public static void assertPublishedImpositions(ExpectedImpositions fixture, WriteOffSnapshot before)
        throws JSONException {
        JSONArray expectedRows = fixture.rows();
        Map<String, Imposition> actualRows = before.impositions();
        assertEquals(expectedRows.length(), actualRows.size(), "Published imposition count");
        assertTrue(actualRows.values().stream().anyMatch(DefendantAccountWriteOffAssertions::isFullyPaidFine),
            "The account must contain a fully paid FO imposition");
        for (int index = 0; index < expectedRows.length(); index++) {
            JSONObject expected = expectedRows.getJSONObject(index);
            BigDecimal imposed = new BigDecimal(expected.getString("amount_imposed")).stripTrailingZeros();
            BigDecimal paid = new BigDecimal(expected.getString("amount_paid")).stripTrailingZeros();
            String resultId = expected.getString("result_id");
            List<Imposition> matches = actualRows.values().stream()
                .filter(row -> row.imposed().abs().compareTo(imposed) == 0 && resultId.equals(row.resultId()))
                .toList();
            assertEquals(1, matches.size(), "Expected one fixture row for " + resultId + " with amount " + imposed);
            Imposition row = matches.getFirst();
            assertStartingAmounts(imposed, paid, row);
            assertCreditor(fixture, expected, row);
        }
    }

    public static String assertWriteOffAccepted(Response response, String previousEtag) {
        assertEquals(201, response.statusCode(), "Full write-off status");
        String committedEtag = response.getHeader("ETag");
        assertTrue(committedEtag != null && !committedEtag.isBlank(), "Write-off must return the committed ETag");
        assertNotEquals(previousEtag, committedEtag, "Write-off must advance the account version");
        return committedEtag;
    }

    public static void assertCommittedWriteOff(WriteOffSnapshot before, WriteOffSnapshot after, String committedEtag,
                                              String reasonCode, String submittedDetails) {
        assertEquals(committedEtag, after.etag(), "Readback must use the committed account version");
        assertEquals("WO", after.accountStatus(), "Account must be written off");
        assertEquals(BigDecimal.ZERO, after.accountAmounts().get("account_balance"), "Account must be settled");
        assertEquals(before.impositions().keySet(), after.impositions().keySet(), "Imposition IDs must be unchanged");

        Set<String> outstandingIds = new HashSet<>();
        before.impositions().forEach((id, starting) -> {
            Imposition refreshed = after.impositions().get(id);
            if (starting.balance().signum() == 0) {
                assertEquals(starting, refreshed, "A settled imposition must be unchanged: " + id);
            } else {
                assertOutstandingImpositionSettled(id, starting, refreshed);
                outstandingIds.add(id);
            }
        });
        assertPostings(before, after, outstandingIds, reasonCode, submittedDetails);
    }

    public static void assertWriteOffForbidden(Response response) {
        assertEquals(403, response.statusCode(), "Wrong-BU write-off HTTP status");
        String contentType = response.contentType().split(";", 2)[0].trim();
        assertEquals("application/problem+json", contentType);
        Map<String, Object> problem = response.jsonPath().getMap("");
        assertEquals(403, problem.get("status"));
        String detail = assertInstanceOf(String.class, problem.get("detail"), "Problem details must include detail");
        assertTrue(detail.toLowerCase(Locale.ROOT).contains("permission"), "Expected a permission denial");
        assertFalse(problem.containsKey("trace") || problem.containsKey("stackTrace")
            || problem.containsKey("stack_trace") || detail.contains("\n\tat "),
            "Problem details must exclude stack traces");
    }

    public static void assertFinancialStateUnchanged(WriteOffSnapshot before, WriteOffSnapshot after) {
        assertEquals(before.etag(), after.etag(), "Rejected write must preserve the version");
        assertEquals(before.accountStatus(), after.accountStatus(), "Rejected write must preserve the status");
        assertEquals(before.accountAmounts(), after.accountAmounts(), "Rejected write must preserve account amounts");
        assertEquals(before.impositions(), after.impositions(), "Rejected write must preserve impositions");
        assertEquals(counts(before.financialHistory()), counts(after.financialHistory()),
            "Rejected write must preserve financial history");
    }

    private static boolean isFullyPaidFine(Imposition row) {
        return "FO".equals(row.resultId()) && row.imposed().signum() != 0 && row.balance().signum() == 0
            && row.imposed().abs().compareTo(row.paid()) == 0;
    }

    static void assertOutstandingImpositionSettled(String id, Imposition starting, Imposition refreshed) {
        assertEquals(starting.resultId(), refreshed.resultId(), "Result code for " + id);
        assertEquals(starting.creditorType(), refreshed.creditorType(), "Creditor type for " + id);
        assertEquals(starting.creditorId(), refreshed.creditorId(), "Creditor ID for " + id);
        assertEquals(starting.organisation(), refreshed.organisation(), "Creditor organisation flag for " + id);
        assertEquals(starting.minorCreditorName(), refreshed.minorCreditorName(), "Minor creditor name for " + id);
        assertEquals(starting.imposed(), refreshed.imposed(), "Imposed amount for " + id);
        assertEquals(BigDecimal.ZERO, refreshed.balance(), "Outstanding balance for " + id);
    }

    private static void assertCreditor(ExpectedImpositions fixture, JSONObject expected, Imposition actual)
        throws JSONException {
        if (!expected.isNull("minor_creditor")) {
            JSONObject minor = expected.getJSONObject("minor_creditor");
            boolean organisation = minor.getBoolean("company_flag");
            String name = minor.getString(organisation ? "company_name" : "surname");
            assertMinorCreditor(name, organisation, actual);
        } else if (!expected.isNull("major_creditor_id")) {
            long majorId = expected.getLong("major_creditor_id");
            MajorCreditor selected = fixture.ordinaryMajor().majorId() == majorId ? fixture.ordinaryMajor()
                : fixture.cpsMajor().filter(creditor -> creditor.majorId() == majorId)
                    .orElseThrow(() -> new AssertionError("Unexpected fixture major creditor ID: " + majorId));
            assertEquals("MJ", actual.creditorType());
            assertEquals(selected.accountId(), actual.creditorId());
        } else if ("FCPC".equals(actual.resultId())) {
            assertAutomaticCpsCreditor(fixture.ordinaryMajor().accountId(),
                fixture.cpsMajor().map(MajorCreditor::accountId), actual);
        } else {
            assertEquals("CF", actual.creditorType(), "Central Fund creditor for " + actual.resultId());
        }
    }

    static void assertStartingAmounts(BigDecimal imposed, BigDecimal paid, Imposition actual) {
        assertEquals(0, imposed.negate().compareTo(actual.imposed()),
            "Starting imposed amount for " + actual.resultId());
        assertEquals(paid, actual.paid(), "Starting paid amount for " + actual.resultId());
        assertEquals(0, paid.subtract(imposed).compareTo(actual.balance()),
            "Starting balance for " + actual.resultId());
    }

    static void assertMinorCreditor(String name, boolean organisation, Imposition actual) {
        assertEquals("MN", actual.creditorType());
        assertEquals(organisation, actual.organisation());
        assertEquals(name, actual.minorCreditorName(), "Minor creditor identity for " + actual.resultId());
    }

    static void assertAutomaticCpsCreditor(String ordinaryMajorId, Optional<String> cpsId, Imposition actual) {
        assertEquals("MJ", actual.creditorType(), "FCPC uses the BU's automatic CPS creditor");
        assertNotEquals(ordinaryMajorId, actual.creditorId(), "FCPC must use a CPS creditor");
        cpsId.ifPresent(id -> assertEquals(id, actual.creditorId(), "CPS creditor account for FCPC"));
    }

    private static void assertPostings(WriteOffSnapshot before, WriteOffSnapshot after, Set<String> outstandingIds,
                                       String reasonCode, String submittedDetails) {
        Map<JsonNode, Long> remaining = new HashMap<>(counts(after.financialHistory()));
        counts(before.financialHistory()).forEach((item, count) -> {
            long afterCount = remaining.getOrDefault(item, 0L);
            assertTrue(afterCount >= count, "Write-off must preserve existing financial history");
            if (afterCount == count) {
                remaining.remove(item);
            } else {
                remaining.put(item, afterCount - count);
            }
        });

        Set<String> actualIds = new HashSet<>();
        remaining.forEach((item, count) -> {
            assertEquals(1L, count.longValue(), "Write-off financial posting must appear once");
            JsonNode details = item.required("details");
            assertEquals("WRTOFF", details.requiredAt("/transactionType/transactionType").asText());
            assertEquals("impositions", details.required("associatedRecordType").asText());
            JsonNode recordId = details.required("associatedRecordId");
            assertTrue(recordId.isTextual(), "History association ID must be a string");
            String impositionId = recordId.asText();
            assertTrue(outstandingIds.contains(impositionId), "Unexpected write-off posting for imposition "
                + impositionId);
            assertTrue(actualIds.add(impositionId), "Duplicate write-off posting for imposition " + impositionId);
            assertEquals(submittedDetails, details.required("additionalInformation").asText());
            assertEquals(reasonCode, details.requiredAt("/writeOff/writeOffType").asText());
        });
        assertEquals(outstandingIds, actualIds, "Each outstanding imposition must receive one write-off posting");
    }

    private static Map<JsonNode, Long> counts(List<JsonNode> items) {
        return items.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }
}
