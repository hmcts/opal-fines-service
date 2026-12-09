package uk.gov.hmcts.opal.steps.defendantaccount;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.actions.defendantaccount.DefendantAccountWriteOffActions.Imposition;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static uk.gov.hmcts.opal.steps.defendantaccount.DefendantAccountWriteOffStepDef.assertAutomaticCpsCreditor;
import static uk.gov.hmcts.opal.steps.defendantaccount.DefendantAccountWriteOffStepDef.assertMinorCreditor;
import static uk.gov.hmcts.opal.steps.defendantaccount.DefendantAccountWriteOffStepDef.assertOutstandingImpositionSettled;
import static uk.gov.hmcts.opal.steps.defendantaccount.DefendantAccountWriteOffStepDef.assertStartingAmounts;

class DefendantAccountWriteOffStepDefTest {

    private static final BigDecimal AMOUNT = BigDecimal.TEN;
    private static final Imposition ORIGINAL =
        new Imposition("FCOMP", "MJ", "10", null, null, AMOUNT.negate(), BigDecimal.ZERO, AMOUNT.negate());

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
}
