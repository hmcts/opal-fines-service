package uk.gov.hmcts.opal.assertions.defendantaccount;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.Imposition;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.WriteOffSnapshot;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions.assertAutomaticCpsCreditor;
import static uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions.assertCommittedWriteOff;
import static uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions.assertMinorCreditor;
import static uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions.assertOutstandingImpositionSettled;
import static uk.gov.hmcts.opal.assertions.defendantaccount.DefendantAccountWriteOffAssertions.assertStartingAmounts;

class DefendantAccountWriteOffAssertionsTest {

    private static final BigDecimal AMOUNT = BigDecimal.TEN;
    private static final String REASON = "JCAM-A";
    private static final String DETAILS = "Functional full write-off";
    private static final JsonMapper JSON = new JsonMapper();
    private static final Imposition ORIGINAL =
        new Imposition("FCOMP", "MJ", "10", null, null, AMOUNT.negate(), BigDecimal.ZERO, AMOUNT.negate());
    private static final Imposition FULLY_PAID_FINE =
        new Imposition("FO", "CF", "30", null, null, AMOUNT.negate(), AMOUNT, BigDecimal.ZERO);
    private static final WriteOffSnapshot BEFORE = new WriteOffSnapshot("1", 77, "L",
        Map.of("account_balance", AMOUNT.negate()), Map.of("1", ORIGINAL, "2", FULLY_PAID_FINE), List.of());

    @Test
    void acceptsTheWriteOffWhenThePaidFineIsUnchangedAndReceivesNoPosting() {
        WriteOffSnapshot after = committed(FULLY_PAID_FINE, List.of(posting("1")));
        assertDoesNotThrow(() -> assertCommittedWriteOff(BEFORE, after, "2", REASON, DETAILS));
    }

    @Test
    void rejectsAChangeToTheFullyPaidFine() {
        Imposition changed = new Imposition("FO", "CF", "30", null, null,
            AMOUNT.negate(), AMOUNT.subtract(BigDecimal.ONE), BigDecimal.ONE.negate());

        WriteOffSnapshot after = committed(changed, List.of(posting("1")));
        assertThrows(AssertionError.class, () -> assertCommittedWriteOff(BEFORE, after, "2", REASON, DETAILS));
    }

    @Test
    void rejectsAnExtraPostingForTheFullyPaidFine() {
        WriteOffSnapshot after = committed(FULLY_PAID_FINE, List.of(posting("1"), posting("2")));
        assertThrows(AssertionError.class, () -> assertCommittedWriteOff(BEFORE, after, "2", REASON, DETAILS));
    }

    @Test
    void acceptsSettlementOfTheOriginalImposition() {
        assertDoesNotThrow(() -> assertOutstandingImpositionSettled("1", ORIGINAL, settled("FCOMP", "10")));
    }

    @Test
    void rejectsSettlementIfTheCreditorChanged() {
        assertThrows(AssertionError.class,
            () -> assertOutstandingImpositionSettled("1", ORIGINAL, settled("FCOMP", "11")));
    }

    @Test
    void rejectsSettlementIfTheResultChanged() {
        assertThrows(AssertionError.class,
            () -> assertOutstandingImpositionSettled("1", ORIGINAL, settled("FCOST", "10")));
    }

    @Test
    void rejectsTheWrongMinorCreditorWithTheSameOrganisationFlag() {
        Imposition wrongCreditor = new Imposition("FCOMP", "MN", "12", false, "FCOSTIndividual",
            AMOUNT.negate(), BigDecimal.ZERO, AMOUNT.negate());
        assertThrows(AssertionError.class, () -> assertMinorCreditor("FCOMPIndividual", false, wrongCreditor));
    }

    @Test
    void rejectsTheOrdinaryMajorCreditorForAutomaticCps() {
        Imposition wrongCreditor = new Imposition("FCPC", "MJ", "10", null, null,
            AMOUNT.negate(), BigDecimal.ZERO, AMOUNT.negate());
        assertThrows(AssertionError.class, () -> assertAutomaticCpsCreditor("10", Optional.of("20"),
            wrongCreditor));
        assertThrows(AssertionError.class, () -> assertAutomaticCpsCreditor("10", Optional.empty(), wrongCreditor));
    }

    @Test
    void rejectsACreditInPlaceOfThePublishedDebit() {
        Imposition credit = new Imposition("FCOMP", "MJ", "10", null, null,
            AMOUNT, BigDecimal.ZERO, AMOUNT);
        assertDoesNotThrow(() -> assertStartingAmounts(AMOUNT, BigDecimal.ZERO, ORIGINAL));
        assertThrows(AssertionError.class, () -> assertStartingAmounts(AMOUNT, BigDecimal.ZERO, credit));
    }

    private static Imposition settled(String result, String creditorId) {
        return new Imposition(result, "MJ", creditorId, null, null, AMOUNT.negate(), AMOUNT, BigDecimal.ZERO);
    }

    private static WriteOffSnapshot committed(Imposition paidFine, List<JsonNode> postings) {
        return new WriteOffSnapshot("2", 77, "WO", Map.of("account_balance", BigDecimal.ZERO),
            Map.of("1", settled("FCOMP", "10"), "2", paidFine), postings);
    }

    private static JsonNode posting(String id) {
        return JSON.readTree("""
            {
              "type": "Financial",
              "details": {
                "transactionType": {"transactionType": "WRTOFF"},
                "associatedRecordType": "impositions",
                "associatedRecordId": "%s",
                "additionalInformation": "%s",
                "writeOff": {"writeOffType": "%s"}
              }
            }
            """.formatted(id, DETAILS, REASON));
    }
}
