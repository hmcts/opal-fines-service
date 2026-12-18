package uk.gov.hmcts.opal.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;

import java.math.BigDecimal;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@DisplayName("PO-10796 suspense court fees and control totals integration tests")
@Sql(
    scripts = "classpath:db/insertData/insert_po_10796_suspense_court_fees_and_control_totals.sql",
    executionPhase = BEFORE_TEST_CLASS
)
@Sql(
    scripts = "classpath:db/deleteData/delete_po_10796_suspense_court_fees_and_control_totals.sql",
    executionPhase = AFTER_TEST_CLASS
)
class SuspenseCourtFeesAndControlTotalsIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {

    private static final short SUCCESS_BUSINESS_UNIT_ID = 32761;
    private static final short STALE_BUSINESS_UNIT_ID = 32762;
    private static final long SUCCESS_SUSPENSE_ITEM_ID = 9_990_001_079_601L;
    private static final long STALE_SUSPENSE_ITEM_ID = 9_990_001_079_602L;
    private static final long SUCCESS_COURT_FEE_RECEIVED_ID = 9_997_001_079_601L;
    private static final long STALE_COURT_FEE_RECEIVED_ID = 9_997_001_079_602L;
    private static final long SUCCESS_RP_TRANSACTION_ID = 9_994_001_079_602L;
    private static final long STALE_CF_TRANSACTION_ID = 9_994_001_079_603L;
    private static final BigDecimal REPAYMENT_AMOUNT = new BigDecimal("100.00");

    @Test
    @JiraStory("PO-10796")
    @JiraEpic("PO-2997")
    @DisplayName("Updates the receipt, overpayment and control total and increments the version")
    void updatesReceiptOverpaymentControlTotalAndVersionTogether() {
        callProcedure(SUCCESS_SUSPENSE_ITEM_ID, 1L);

        Short remainingFeeCount = jdbcTemplate.queryForObject(
            "SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = ?",
            Short.class,
            SUCCESS_COURT_FEE_RECEIVED_ID
        );
        assertThat(remainingFeeCount).isEqualTo((short) 3);

        Long overpaymentTransactionId = jdbcTemplate.queryForObject(
            "SELECT suspense_transaction_id FROM court_fees_received "
                + "WHERE business_unit_id = ? AND overpayment",
            Long.class,
            SUCCESS_BUSINESS_UNIT_ID
        );
        assertThat(overpaymentTransactionId).isEqualTo(SUCCESS_RP_TRANSACTION_ID);

        Short overpaymentFeeCount = jdbcTemplate.queryForObject(
            "SELECT number_of_items FROM court_fees_received "
                + "WHERE business_unit_id = ? AND overpayment",
            Short.class,
            SUCCESS_BUSINESS_UNIT_ID
        );
        assertThat(overpaymentFeeCount).isZero();

        BigDecimal controlTotalAmount = jdbcTemplate.queryForObject(
            "SELECT amount FROM control_totals WHERE business_unit_id = ? AND item_number = 82",
            BigDecimal.class,
            SUCCESS_BUSINESS_UNIT_ID
        );
        assertThat(controlTotalAmount).isEqualByComparingTo("-100.00");

        String associatedRecordType = jdbcTemplate.queryForObject(
            "SELECT associated_record_type FROM control_totals "
                + "WHERE business_unit_id = ? AND item_number = 82",
            String.class,
            SUCCESS_BUSINESS_UNIT_ID
        );
        String associatedRecordId = jdbcTemplate.queryForObject(
            "SELECT associated_record_id FROM control_totals "
                + "WHERE business_unit_id = ? AND item_number = 82",
            String.class,
            SUCCESS_BUSINESS_UNIT_ID
        );
        assertThat(associatedRecordType).isEqualTo("suspense_transactions");
        assertThat(associatedRecordId).isEqualTo(Long.toString(SUCCESS_RP_TRANSACTION_ID));

        Long versionNumber = jdbcTemplate.queryForObject(
            "SELECT version_number FROM suspense_items WHERE suspense_item_id = ?",
            Long.class,
            SUCCESS_SUSPENSE_ITEM_ID
        );
        assertThat(versionNumber).isEqualTo(2L);
    }

    @Test
    @JiraStory("PO-10796")
    @JiraEpic("PO-2997")
    @DisplayName("Rolls back receipt, overpayment and control-total changes for a stale version")
    void rollsBackChangesWhenVersionIsStale() {
        assertThatThrownBy(() -> callProcedure(STALE_SUSPENSE_ITEM_ID, 0L))
            .isInstanceOf(DataAccessException.class)
            .satisfies(exception -> {
                SQLException sqlException = sqlException(exception);
                assertThat(sqlException.getSQLState()).isEqualTo("P5005");
                assertThat(sqlException.getMessage()).contains("Some information on this page may be out of date.");
            });

        Integer receiptCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM court_fees_received WHERE business_unit_id = ?",
            Integer.class,
            STALE_BUSINESS_UNIT_ID
        );
        assertThat(receiptCount).isEqualTo(1);

        Short remainingFeeCount = jdbcTemplate.queryForObject(
            "SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = ?",
            Short.class,
            STALE_COURT_FEE_RECEIVED_ID
        );
        assertThat(remainingFeeCount).isEqualTo((short) 1);

        Boolean overpayment = jdbcTemplate.queryForObject(
            "SELECT overpayment FROM court_fees_received WHERE court_fee_received_id = ?",
            Boolean.class,
            STALE_COURT_FEE_RECEIVED_ID
        );
        assertThat(overpayment).isFalse();

        Long receiptTransactionId = jdbcTemplate.queryForObject(
            "SELECT suspense_transaction_id FROM court_fees_received WHERE court_fee_received_id = ?",
            Long.class,
            STALE_COURT_FEE_RECEIVED_ID
        );
        assertThat(receiptTransactionId).isEqualTo(STALE_CF_TRANSACTION_ID);

        Integer controlTotalCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM control_totals WHERE business_unit_id = ? AND item_number = 82",
            Integer.class,
            STALE_BUSINESS_UNIT_ID
        );
        assertThat(controlTotalCount).isZero();

        Long versionNumber = jdbcTemplate.queryForObject(
            "SELECT version_number FROM suspense_items WHERE suspense_item_id = ?",
            Long.class,
            STALE_SUSPENSE_ITEM_ID
        );
        assertThat(versionNumber).isEqualTo(1L);
    }

    private void callProcedure(long suspenseItemId, long expectedVersion) {
        jdbcTemplate.update(
            "CALL public.p_suspense_court_fees_and_control_totals(?, ?, ?)",
            suspenseItemId,
            expectedVersion,
            REPAYMENT_AMOUNT
        );
    }

    private SQLException sqlException(Throwable exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof SQLException sqlException) {
                return sqlException;
            }
            cause = cause.getCause();
        }
        throw new AssertionError("Expected the database exception to be caused by an SQLException", exception);
    }
}
