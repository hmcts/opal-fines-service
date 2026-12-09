package uk.gov.hmcts.opal.steps.defendantaccount;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.Imposition;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.MajorCreditor;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.WriteOffSnapshot;
import uk.gov.hmcts.opal.actions.draftaccount.DraftAccountRequestFactory;
import uk.gov.hmcts.opal.steps.BaseStepDef;
import uk.gov.hmcts.opal.steps.BearerTokenStepDef;
import uk.gov.hmcts.opal.workflows.defendantaccount.DefendantAccountEnforcementWorkflow;
import uk.gov.hmcts.opal.workflows.defendantaccount.FullWriteOffAccountFixture;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DefendantAccountWriteOffStepDef extends BaseStepDef {

    private static final Logger LOG = LoggerFactory.getLogger(DefendantAccountWriteOffStepDef.class);
    private static final String TEST_USER_DOMAIN = "@dev.platform.hmcts.net";
    private static final String DRAFT_REVIEWER = "opal-test-11" + TEST_USER_DOMAIN;
    private static final String MATRIX_FIXTURE = "draftAccounts/accountJson/fullWriteOffAccount.json";
    private static final String BASIC_FIXTURE = "draftAccounts/accountJson/enforcementAccount.json";
    private static final String DETAILS = "Functional full write-off";

    private final DraftAccountRequestFactory draftRequests = new DraftAccountRequestFactory();
    private final DefendantAccountEnforcementWorkflow publication = new DefendantAccountEnforcementWorkflow();
    private final DefendantAccountWriteOffActions writeOff = new DefendantAccountWriteOffActions();

    private int owningBusinessUnit;
    private JSONArray expectedRows;
    private Map<Long, String> selectedMajorAccountIds;
    private String ordinaryMajorAccountId;
    private Optional<String> cpsAccountId = Optional.empty();
    private WriteOffSnapshot before;
    private String reasonCode;
    private Response result;

    @Given("a write-off account exists in BU {int} using the {word} fixture")
    public void createWriteOffAccount(int businessUnit, String fixture) throws JSONException, IOException {
        owningBusinessUnit = businessUnit;
        boolean matrix = switch (fixture) {
            case "matrix" -> true;
            case "basic" -> false;
            default -> throw new IllegalArgumentException("Unknown write-off fixture " + fixture);
        };
        actAs(BearerTokenStepDef.DEFAULT_USER);
        String courtId = matrix ? "770000000001" : "730000000043";
        JSONObject request = draftRequests.buildCreateRequestBody(Map.of(
            "business_unit_id", String.valueOf(businessUnit),
            "source", "MAC",
            "account", matrix ? MATRIX_FIXTURE : BASIC_FIXTURE,
            "account_type", "Fine",
            "account_status", "Submitted",
            "account_enforcement_court_id", courtId));

        JSONObject prepared = matrix ? prepareMatrix(request) : FullWriteOffAccountFixture.prepare(
            request, FullWriteOffAccountFixture.nextSuffix(), OptionalLong.empty(), OptionalLong.empty());
        publication.createEnforceableDefendantAccount(prepared, DRAFT_REVIEWER);
    }

    @Given("I record the write-off account state as {string}")
    public void recordStartingState(String user) throws JSONException {
        actAs(user + TEST_USER_DOMAIN);
        before = writeOff.readSnapshot(accountId());
        assertEquals(owningBusinessUnit, before.businessUnit(), "Published account must be in the scenario BU");
        assertEquals("L", before.accountStatus(), "Published account must be live");
        assertTrue(before.accountAmounts().get("account_balance").signum() != 0,
            "Published account must have an outstanding balance");
        assertTrue(before.impositions().values().stream().anyMatch(row -> row.balance().signum() != 0),
            "Published account must contain an outstanding imposition");
        if (expectedRows != null) {
            assertFixtureRows(before.impositions());
        }
    }

    @When("I submit a full administrative write-off for the account")
    public void submitFullWriteOff() throws JSONException {
        reasonCode = writeOff.readAdminReason();
        result = writeOff.postFull(accountId(), before.etag(), reasonCode, DETAILS);
    }

    @Then("the full write-off settles each outstanding imposition exactly once")
    public void assertFullWriteOff() {
        assertEquals(201, result.statusCode(), "Full write-off status");
        String committedEtag = result.getHeader("ETag");
        assertTrue(dataExists(committedEtag), "Write-off response must include the committed ETag");
        assertNotEquals(before.etag(), committedEtag, "Write-off must advance the account version");

        WriteOffSnapshot after = writeOff.readSnapshot(accountId());
        assertEquals(committedEtag, after.etag(), "Readback must use the committed account version");
        assertEquals("WO", after.accountStatus(), "Account must be written off");
        assertEquals(BigDecimal.ZERO, after.accountAmounts().get("account_balance"), "Account must be settled");
        assertEquals(before.impositions().keySet(), after.impositions().keySet(), "Imposition IDs must be unchanged");

        Set<String> writtenOff = new HashSet<>();
        before.impositions().forEach((id, starting) -> {
            Imposition refreshed = after.impositions().get(id);
            if (starting.balance().signum() == 0) {
                assertEquals(starting, refreshed, "A settled imposition must be unchanged: " + id);
            } else {
                assertOutstandingImpositionSettled(id, starting, refreshed);
                writtenOff.add(id);
            }
        });
        assertPostings(after, writtenOff);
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

    @Then("the write-off is forbidden and the financial state is unchanged")
    public void assertWrongBusinessUnitWriteOff() {
        JsonNode problem = writeOff.body(result, 403, "Wrong-BU write-off");
        String contentType = result.contentType().split(";", 2)[0].trim();
        assertEquals("application/problem+json", contentType);
        assertEquals(403, problem.required("status").asInt());
        String detail = problem.required("detail").asText();
        assertTrue(detail.toLowerCase(Locale.ROOT).contains("permission"), "Expected a permission denial");
        assertFalse(problem.has("trace") || problem.has("stackTrace") || problem.has("stack_trace")
            || detail.contains("\n\tat "), "Problem details must exclude stack traces");

        WriteOffSnapshot after = writeOff.readSnapshot(accountId());
        assertEquals(before.etag(), after.etag(), "Rejected write must preserve the version");
        assertEquals(before.accountStatus(), after.accountStatus(), "Rejected write must preserve the status");
        assertEquals(before.accountAmounts(), after.accountAmounts(), "Rejected write must preserve account amounts");
        assertEquals(before.impositions(), after.impositions(), "Rejected write must preserve impositions");
        assertEquals(counts(before.financialHistory()), counts(after.financialHistory()),
            "Rejected write must preserve financial history");
    }

    private JSONObject prepareMatrix(JSONObject request) throws JSONException {
        List<MajorCreditor> creditors = writeOff.readSelectableMajorCreditors(owningBusinessUnit);
        MajorCreditor ordinary = creditors.stream().filter(creditor -> !creditor.prosecutionService()).findFirst()
            .orElseThrow(() -> new AssertionError("BU 77 requires a selectable non-CPS major creditor"));
        Optional<MajorCreditor> cps = creditors.stream().filter(MajorCreditor::prosecutionService).findFirst();
        if (cps.isEmpty()) {
            LOG.info("BU 77 catalogue has no selectable CPS major creditor for the conditional FCOMP row");
        }
        Map<Long, String> accountIds = new HashMap<>();
        accountIds.put(ordinary.majorId(), ordinary.accountId());
        cps.ifPresent(creditor -> accountIds.put(creditor.majorId(), creditor.accountId()));
        selectedMajorAccountIds = Map.copyOf(accountIds);
        ordinaryMajorAccountId = ordinary.accountId();
        cpsAccountId = cps.map(MajorCreditor::accountId);

        OptionalLong cpsMajorId = cps.isPresent() ? OptionalLong.of(cps.get().majorId()) : OptionalLong.empty();
        JSONObject prepared = FullWriteOffAccountFixture.prepare(
            request, FullWriteOffAccountFixture.nextSuffix(), OptionalLong.of(ordinary.majorId()), cpsMajorId);
        expectedRows = prepared.getJSONObject("account").getJSONArray("offences")
            .getJSONObject(0).getJSONArray("impositions");
        return prepared;
    }

    private void assertFixtureRows(Map<String, Imposition> actualRows) throws JSONException {
        assertEquals(expectedRows.length(), actualRows.size(), "Published imposition count");
        assertTrue(actualRows.values().stream().anyMatch(row -> row.balance().signum() == 0),
            "The matrix must include a settled imposition");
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
            assertCreditor(expected, row);
        }
    }

    private void assertCreditor(JSONObject expected, Imposition actual) throws JSONException {
        if (expected.has("minor_creditor")) {
            JSONObject minor = expected.getJSONObject("minor_creditor");
            boolean organisation = minor.getBoolean("company_flag");
            String name = minor.getString(organisation ? "company_name" : "surname");
            assertMinorCreditor(name, organisation, actual);
        } else if (expected.has("major_creditor_id")) {
            assertEquals("MJ", actual.creditorType());
            assertEquals(selectedMajorAccountIds.get(expected.getLong("major_creditor_id")), actual.creditorId());
        } else if ("FCPC".equals(actual.resultId())) {
            assertAutomaticCpsCreditor(ordinaryMajorAccountId, cpsAccountId, actual);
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

    private void assertPostings(WriteOffSnapshot after, Set<String> expectedIds) {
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
            assertTrue(actualIds.add(recordId.asText()), "Duplicate write-off posting for imposition " + recordId);
            assertEquals(DETAILS, details.required("additionalInformation").asText());
            assertEquals(reasonCode, details.requiredAt("/writeOff/writeOffType").asText());
        });
        assertEquals(expectedIds, actualIds, "Exactly the outstanding impositions must receive a write-off posting");
    }

    private static Map<JsonNode, Long> counts(List<JsonNode> items) {
        return items.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    private String accountId() {
        return scenarioContext().getCreatedDefendantAccountIdOrFail();
    }

    private void actAs(String user) {
        String token = BearerTokenStepDef.getAccessTokenForUser(user);
        assertNotNull(token, "The scenario actor must have an access token");
        BearerTokenStepDef.setTokenOverride(token);
        scenarioContext().setCurrentUser(user);
    }
}
