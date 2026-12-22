/**
 * CGI OPAL Program
 *
 * MODULE      : p_create_allocation_unit_tests.sql
 *
 * DESCRIPTION : Standalone PO-12501 DB-04 checks for V1_418 on fresh and upgraded PostgreSQL 17.
 *
 * VERSION HISTORY:
 *
 * Date        Author        Version       Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * 10/12/2026  P Brumby      1.0           PO-12501 Verify the write-off allocation procedure
 */

\timing on

BEGIN;
SET LOCAL plpgsql.check_asserts = on;
SET LOCAL search_path = public, pg_temp;

DO $setup$
BEGIN
    RAISE NOTICE '=== Test setup ===';
END;
$setup$;

INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
VALUES (9925, 'Allocation Test Unit', 'U251', 'Accounting Division');

INSERT INTO creditor_accounts (
    creditor_account_id, business_unit_id, account_number, creditor_account_type,
    prosecution_service, repayment, hold_payout, pay_by_bacs
)
VALUES (999900012501, 9925, 'UT12501-CREDITOR', 'CF', FALSE, FALSE, FALSE, FALSE);

INSERT INTO defendant_accounts (
    defendant_account_id, business_unit_id, account_number, amount_imposed,
    amount_paid, account_balance, account_status, account_type, version_number
)
VALUES (999900012501, 9925, 'UT12501-A', 100.00, 0.00, 100.00, 'L', 'Fine', 1),
       (999900012502, 9925, 'UT12501-B', 100.00, 0.00, 100.00, 'L', 'Fine', 1);

INSERT INTO results (
    result_id, result_title, result_type, active, imposition, imposition_category,
    imposition_allocation_priority, imposition_accruing, imposition_creditor,
    enforcement, enforcement_override, further_enforcement_warn,
    further_enforcement_disallow, enforcement_hold, requires_enforcer,
    generates_hearing, generates_warrant, collection_order, extend_ttp_disallow,
    extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies, manual_enforcement
)
VALUES (
    'UT2501', 'Allocation Test Result', 'Result', TRUE, TRUE, NULL,
    1, FALSE, 'CF', FALSE, FALSE, FALSE, FALSE, FALSE, FALSE,
    FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE
);

INSERT INTO impositions (
    imposition_id, defendant_account_id, posted_date, result_id,
    imposed_amount, paid_amount, creditor_account_id, completed
)
VALUES (999900012501, 999900012501, TIMESTAMP '2001-01-01 01:00:00', 'UT2501',
        100.00, 0.00, 999900012501, FALSE);

INSERT INTO defendant_transactions (
    defendant_transaction_id, defendant_account_id, posted_date, transaction_type, transaction_amount, text
)
VALUES (999900012501, 999900012501, TIMESTAMP '2002-02-03 04:05:06.123456', 'WRTOFF', 100.00, 'synthetic-reason-marker'),
       (999900012502, 999900012501, TIMESTAMP '2003-03-04 05:06:07.654321', 'WRTOFF', 0.01, NULL),
       (999900012503, 999900012502, TIMESTAMP '2004-04-05 06:07:08', 'WRTOFF', 10.00, NULL),
       (999900012504, 999900012501, TIMESTAMP '2005-05-06 07:08:09', 'PAYMNT', 10.00, NULL),
       (999900012505, 999900012501, TIMESTAMP '2006-06-07 08:09:10', NULL, 10.00, NULL);

DO $test$
DECLARE
    v_test RECORD;
    v_sqlstate TEXT;
    v_message TEXT;
    v_detail TEXT;
    v_hint TEXT;
    v_context TEXT;
    v_allocation_id BIGINT;
    v_test_number INTEGER := 1;
BEGIN
    RAISE NOTICE '=== Test %: Verify procedure signature ===', v_test_number;
    ASSERT EXISTS (
        SELECT 1
          FROM pg_proc
         WHERE oid = 'p_create_allocation(bigint,bigint,numeric)'::REGPROCEDURE
           AND prokind = 'p'
           AND proargmodes IS NULL
           AND proargnames = ARRAY['imposition_id', 'defendant_transaction_id', 'write_off_amount']
    ), 'Expected one three-input procedure with the approved parameter names';
    RAISE NOTICE 'TEST % PASSED', v_test_number;

    FOR v_test IN
        SELECT *
          FROM (VALUES
              (2, 'Create a full write-off allocation', 999900012501::BIGINT,
               100.00, TIMESTAMP '2002-02-03 04:05:06.123456'),
              (3, 'Create a partial allocation of one penny', 999900012502::BIGINT,
               0.0100, TIMESTAMP '2003-03-04 05:06:07.654321'),
              (4, 'Store the largest exactly representable amount', 999900012502::BIGINT,
               9999999999999999.99, TIMESTAMP '2003-03-04 05:06:07.654321')
          ) AS cases(test_number, label, transaction_id, amount, posted_date)
         ORDER BY test_number
    LOOP
        RAISE NOTICE '=== Test %: % ===', v_test.test_number, v_test.label;
        CALL p_create_allocation(999900012501, v_test.transaction_id, v_test.amount);
        v_allocation_id := CURRVAL('allocation_id_seq');

        ASSERT (SELECT COUNT(*) FROM allocations
                WHERE imposition_id = 999900012501
                  AND defendant_transaction_id = v_test.transaction_id
                  AND allocated_amount = v_test.amount) = 1, 'Expected one allocation for the call';
        ASSERT EXISTS (
            SELECT 1 FROM allocations
             WHERE allocation_id = v_allocation_id
               AND imposition_id = 999900012501
               AND defendant_transaction_id = v_test.transaction_id
               AND allocated_date = v_test.posted_date
               AND allocated_amount = v_test.amount
               AND transaction_type = 'WRTOFF'
               AND allocation_function = 'p_write_off_imposition'
        ), 'Allocation did not match the linked transaction and supplied amount';
        RAISE NOTICE 'TEST % PASSED', v_test.test_number;
    END LOOP;

    v_test_number := 5;
    RAISE NOTICE '=== Test %: Repeat a successful allocation call ===', v_test_number;
    CALL p_create_allocation(999900012501, 999900012502, 0.01);
    ASSERT (SELECT COUNT(*) FROM allocations
            WHERE imposition_id = 999900012501 AND defendant_transaction_id = 999900012502
              AND allocated_amount = 0.01) = 2, 'A repeated successful call must insert a new row';
    RAISE NOTICE 'TEST % PASSED', v_test_number;

    FOR v_test IN
        SELECT *
          FROM (VALUES
              (6, 'missing transaction', 999900012501::BIGINT, 999900012599::BIGINT, 12.51::NUMERIC, 'P4201',
               'defendant transaction not found for the supplied defendant_transaction_id'),
              (7, 'null imposition', NULL, 999900012501, 12.51, 'P4202', 'imposition_id is required'),
              (8, 'null transaction', 999900012501, NULL, 12.51, 'P4203', 'defendant_transaction_id is required'),
              (9, 'null amount', 999900012501, 999900012501, NULL, 'P4204', 'write_off_amount is required'),
              (10, 'zero amount', 999900012501, 999900012501, 0, 'P4205', NULL),
              (11, 'negative amount', 999900012501, 999900012501, -12.51, 'P4205', NULL),
              (12, 'fractional penny', 999900012501, 999900012501, 0.005, 'P4205', NULL),
              (13, 'overflow', 999900012501, 999900012501, 10000000000000000.00, 'P4205', NULL),
              (14, 'NaN', 999900012501, 999900012501, 'NaN'::NUMERIC, 'P4205', NULL),
              (15, 'positive infinity', 999900012501, 999900012501, 'Infinity'::NUMERIC, 'P4205', NULL),
              (16, 'negative infinity', 999900012501, 999900012501, '-Infinity'::NUMERIC, 'P4205', NULL),
              (17, 'missing imposition', 999900012599, 999900012501, 12.51, 'P4206',
               'imposition not found for the supplied imposition_id'),
              (18, 'mismatched account', 999900012501, 999900012503, 12.51, 'P4207',
               'imposition and defendant transaction must belong to the same defendant account'),
              (19, 'wrong transaction type', 999900012501, 999900012504, 12.51, 'P4208',
               'linked defendant transaction must have transaction type WRTOFF'),
              (20, 'null transaction type', 999900012501, 999900012505, 12.51, 'P4208',
               'linked defendant transaction must have transaction type WRTOFF')
          ) AS cases(test_number, label, imposition_id, transaction_id, amount, expected_state, expected_message)
         ORDER BY test_number
    LOOP
        v_test_number := v_test.test_number;
        RAISE NOTICE '=== Test %: Reject % ===', v_test_number, v_test.label;
        BEGIN
            CALL p_create_allocation(v_test.imposition_id, v_test.transaction_id, v_test.amount);
            RAISE EXCEPTION 'Expected rejection for %', v_test.label;
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS v_sqlstate = RETURNED_SQLSTATE, v_message = MESSAGE_TEXT,
                    v_detail = PG_EXCEPTION_DETAIL, v_hint = PG_EXCEPTION_HINT, v_context = PG_EXCEPTION_CONTEXT;

                ASSERT v_sqlstate = v_test.expected_state, FORMAT('Wrong SQLSTATE for %s', v_test.label);
                ASSERT v_message = 'p_create_allocation: ' || COALESCE(
                    v_test.expected_message, 'write_off_amount must be positive and exactly representable as numeric(18,2)'
                ), FORMAT('Wrong message for %s', v_test.label);
                ASSERT v_detail = '' AND v_hint = '', FORMAT('Unexpected detail or hint for %s', v_test.label);
                ASSERT v_context !~ '9999000125|12[.]51|synthetic-reason-marker', 'Unexpected fixture values in context';
        END;

        ASSERT (SELECT COUNT(*) FROM allocations WHERE imposition_id = 999900012501) = 4,
            'Rejected calls must not insert allocations';
        RAISE NOTICE 'TEST % PASSED', v_test_number;
    END LOOP;
END;
$test$;

DO $test$
DECLARE
    v_collision_id BIGINT;
    v_message TEXT;
    v_detail TEXT;
    v_hint TEXT;
    v_context TEXT;
BEGIN
    RAISE NOTICE '=== Test 21: Preserve SQLSTATE 23505 for an allocation key collision ===';
    v_collision_id := NEXTVAL('allocation_id_seq') + 1;

    INSERT INTO allocations (
        allocation_id, imposition_id, allocated_date, allocated_amount, transaction_type,
        allocation_function, defendant_transaction_id
    )
    VALUES (v_collision_id, 999900012501, TIMESTAMP '2007-07-08 09:10:11',
            12.51, 'WRTOFF', 'Allocation Test Sentinel', 999900012501);

    BEGIN
        CALL p_create_allocation(999900012501, 999900012501, 12.51);
        RAISE EXCEPTION 'Expected an allocation key collision';
    EXCEPTION
        WHEN UNIQUE_VIOLATION THEN
            GET STACKED DIAGNOSTICS v_message = MESSAGE_TEXT, v_detail = PG_EXCEPTION_DETAIL,
                v_hint = PG_EXCEPTION_HINT, v_context = PG_EXCEPTION_CONTEXT;

            ASSERT v_message = 'p_create_allocation: allocation could not be persisted', 'Wrong collision message';
            ASSERT v_detail = '' AND v_hint = '', 'Native collision detail or hint was exposed';
            ASSERT POSITION(v_collision_id::TEXT IN v_context) = 0, 'The colliding key was exposed';
    END;

    ASSERT (SELECT COUNT(*) FROM allocations WHERE imposition_id = 999900012501) = 5,
        'The failed insert must not create another allocation';
    ASSERT EXISTS (SELECT 1 FROM allocations
                   WHERE allocation_id = v_collision_id AND allocation_function = 'Allocation Test Sentinel'),
        'The existing allocation must survive';
    RAISE NOTICE 'TEST 21 PASSED';
END;
$test$;

DO $test$
BEGIN
    RAISE NOTICE '=== Cleanup data after tests ===';

    DELETE FROM allocations WHERE imposition_id = 999900012501;
    DELETE FROM defendant_transactions
     WHERE defendant_transaction_id IN (999900012501, 999900012502, 999900012503, 999900012504, 999900012505);
    DELETE FROM impositions WHERE imposition_id = 999900012501;
    DELETE FROM results WHERE result_id = 'UT2501';
    DELETE FROM defendant_accounts WHERE defendant_account_id IN (999900012501, 999900012502);
    DELETE FROM creditor_accounts WHERE creditor_account_id = 999900012501;
    DELETE FROM business_units WHERE business_unit_id = 9925;

    ASSERT NOT EXISTS (SELECT 1 FROM allocations WHERE imposition_id = 999900012501),
        'Cleanup must remove the test allocations';
    ASSERT NOT EXISTS (SELECT 1 FROM business_units WHERE business_unit_id = 9925),
        'Cleanup must remove the test fixtures';
END;
$test$;

COMMIT;

\timing off
