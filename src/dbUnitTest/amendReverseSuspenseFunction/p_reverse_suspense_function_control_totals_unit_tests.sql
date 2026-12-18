/**
* OPAL Program
*
* MODULE      : p_reverse_suspense_function_control_totals_unit_tests.sql
*
* DESCRIPTION : Unit tests for PO-11657 to validate control totals
*               adjustments for standard and dishonoured cheque reversals,
*               transaction association, existing control totals, balance
*               validation and optimistic concurrency rollback.
*               Includes temporary Reversed Payments Report reference
*               data due to the outstanding PO-10345 dependency.
*
* VERSION HISTORY:
*
* Date        Author      Version  Nature of Change
* ----------  ----------  -------  --------------------------------------------
* 15/12/2026  I Chandio   1.0      PO-11657 - Initial unit tests
*
**/

BEGIN;

--------------------------------------------------------------------
-- SETUP: Reversed Payments Report reference data.
-- PO-10345 is blocked due to outstanding permission changes.
-- Reuse the existing PO-10350 integration test fixture approach.
-- Existing reference data is not modified; any inserted fixture is
-- rolled back at the end of this test transaction.
--------------------------------------------------------------------

INSERT INTO reports (
    report_id,
    report_title,
    report_group,
    report_parameters,
    audited_report,
    supports_multi_bu,
    is_bespoke_journey,
    shown_as_worklist,
    retention_period,
    permission,
    supported_file_types,
    can_manually_create
)
VALUES (
    'reversed_payments_report',
    'PO-11657 Test Report Fixture',
    'Cash reports',
    NULL,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    NULL,
    'REVERSE_PAYMENT_REPORT',
    ARRAY['PDF']::r_supported_file_type_enum[],
    TRUE
)
ON CONFLICT (report_id) DO NOTHING;

DO $test$
DECLARE
    v_bu_id business_units.business_unit_id%TYPE;
    v_account_id suspense_accounts.suspense_account_id%TYPE;
    v_item_id suspense_items.suspense_item_id%TYPE;
    v_test_id suspense_items.suspense_item_id%TYPE;
    v_transaction_id suspense_transactions.suspense_transaction_id%TYPE;
    v_reversal_id suspense_transactions.suspense_transaction_id%TYPE;
    v_existing_ct_id control_totals.control_total_id%TYPE;
    v_expected_amount control_totals.amount%TYPE;
    v_actual_amount control_totals.amount%TYPE;
    v_balance suspense_transactions.amount%TYPE;
    v_version suspense_items.version_number%TYPE;
    v_transaction_type suspense_transactions.transaction_type%TYPE;
    v_count INTEGER;
    v_test_number INTEGER;
    v_expected_code TEXT;
    v_expected_detail TEXT;
    v_detail TEXT;
    v_failed BOOLEAN;
    v_control_totals_before JSONB;
    v_control_totals_after JSONB;
    v_reports_before JSONB;
    v_reports_after JSONB;
BEGIN
    --------------------------------------------------------------------
    -- SETUP: Create isolated business unit, account and suspense items.
    -- Reuse the fixture approach from PO-10350.
    --------------------------------------------------------------------
    SELECT candidate::SMALLINT
      INTO v_bu_id
      FROM generate_series(9000, 9999) AS candidate
     WHERE NOT EXISTS (
         SELECT 1 FROM business_units WHERE business_unit_id = candidate
     )
       AND NOT EXISTS (
         SELECT 1 FROM business_units WHERE business_unit_code = candidate::VARCHAR
     )
     LIMIT 1;

    IF v_bu_id IS NULL THEN
        RAISE EXCEPTION 'No unused business unit available for PO-11657 tests';
    END IF;

    INSERT INTO business_units (
        business_unit_id, business_unit_name, business_unit_code, business_unit_type
    ) VALUES (
        v_bu_id, 'PO-11657 Unit Test', v_bu_id::VARCHAR, 'Area'::t_business_unit_type_enum
    );

    SELECT COALESCE(MAX(suspense_account_id), 0) + 100000
      INTO v_account_id FROM suspense_accounts;

    INSERT INTO suspense_accounts (suspense_account_id, business_unit_id, account_number)
    VALUES (v_account_id, v_bu_id, 'PO11657-' || v_bu_id);

    SELECT COALESCE(MAX(suspense_item_id), 0) + 100000
      INTO v_item_id FROM suspense_items;

    -- Item offsets: 0 = RV, 1 = DQ, 2 = stale version,
    -- 3 = negative balance, 4 = zero balance, 5 = existing CT update.
    INSERT INTO suspense_items (
        suspense_item_id, suspense_account_id, suspense_item_number,
        suspense_item_type, created_date, version_number
    )
    SELECT v_item_id + n, v_account_id, v_item_id + n,
           'UN'::t_suspense_item_type_enum, clock_timestamp(), 1
      FROM generate_series(0, 5) AS n;

    SELECT COALESCE(MAX(suspense_transaction_id), 0) + 100000
      INTO v_transaction_id FROM suspense_transactions;

    -- RV has multiple transactions: 100 + 25 = 125.
    -- Zero balance has no transactions, as in the original PO-10350 tests.
    INSERT INTO suspense_transactions (
        suspense_transaction_id, suspense_item_id, posted_date,
        posted_by, posted_by_name, transaction_type, amount
    )
    SELECT v_transaction_id + f.n, v_item_id + f.item_offset,
           clock_timestamp(), 'PO11657_TEST', 'PO-11657 Unit Test',
           'UN'::t_suspense_transaction_type_enum, f.amount
      FROM (VALUES (0, 0, 100.00), (1, 0, 25.00), (2, 1, 75.00),
                   (3, 2, 50.00), (4, 3, -10.00), (5, 5, 40.00))
           AS f(n, item_offset, amount);

    IF EXISTS (SELECT 1 FROM control_totals WHERE business_unit_id = v_bu_id) THEN
        RAISE EXCEPTION 'PO-11657: Expected isolated BU to have no control totals';
    END IF;

    --------------------------------------------------------------------
    -- TESTS 01-02: RV and DQ adjust CT item 8 by the negated balance.
    -- Verify exact association, BU, amount, report, balance and version.
    -- Verify no counter or other control total rows are created.
    --------------------------------------------------------------------
    FOR v_test_number IN 1..2 LOOP
        v_test_id := v_item_id + v_test_number - 1;
        v_expected_amount := CASE WHEN v_test_number = 1 THEN -125.00 ELSE -75.00 END;
        v_transaction_type := CASE WHEN v_test_number = 1
            THEN 'RV'::t_suspense_transaction_type_enum
            ELSE 'DQ'::t_suspense_transaction_type_enum END;

        CALL p_reverse_suspense_function(
            pi_suspense_item_id      => v_test_id,
            pi_suspense_item_version => 1,
            pi_posted_by             => 'PO11657_TEST',
            pi_posted_by_name        => 'PO-11657 Unit Test',
            pi_is_dishonoured_cheque => (v_test_number = 2)
        );

        SELECT suspense_transaction_id, amount
          INTO STRICT v_reversal_id, v_actual_amount
          FROM suspense_transactions
         WHERE suspense_item_id = v_test_id
           AND transaction_type = v_transaction_type;

        IF v_actual_amount IS DISTINCT FROM v_expected_amount THEN
            RAISE EXCEPTION 'TEST % FAILED: Reversal amount %, expected %',
                v_test_number, v_actual_amount, v_expected_amount;
        END IF;

        SELECT COUNT(*), SUM(ct.amount)
          INTO v_count, v_actual_amount
          FROM control_totals ct
         WHERE ct.business_unit_id = v_bu_id
           AND ct.item_number = 8
           AND ct.associated_record_type = 'suspense_transactions'
           AND ct.associated_record_id::TEXT = v_reversal_id::TEXT;

        IF v_count <> 1 OR v_actual_amount IS DISTINCT FROM v_expected_amount THEN
            RAISE EXCEPTION 'TEST % FAILED: CT count %, amount %, expected one row with %',
                v_test_number, v_count, v_actual_amount, v_expected_amount;
        END IF;

        SELECT COUNT(*) INTO v_count FROM control_totals WHERE business_unit_id = v_bu_id;
        IF v_count <> v_test_number THEN
            RAISE EXCEPTION 'TEST % FAILED: Unexpected additional control totals', v_test_number;
        END IF;

        SELECT COUNT(*) INTO v_count
          FROM report_entries
         WHERE business_unit_id = v_bu_id
           AND report_id = 'reversed_payments_report'
           AND associated_record_type = 'suspense_transactions'
           AND associated_record_id = v_reversal_id::VARCHAR;
        IF v_count <> 1 THEN
            RAISE EXCEPTION 'TEST % FAILED: Expected one associated report entry', v_test_number;
        END IF;

        SELECT COALESCE(SUM(amount), 0) INTO v_balance
          FROM suspense_transactions WHERE suspense_item_id = v_test_id;
        SELECT version_number INTO STRICT v_version
          FROM suspense_items WHERE suspense_item_id = v_test_id;
        IF v_balance IS DISTINCT FROM 0 OR v_version IS DISTINCT FROM 2 THEN
            RAISE EXCEPTION 'TEST % FAILED: Balance %, version %', v_test_number, v_balance, v_version;
        END IF;

        RAISE NOTICE 'TEST % PASSED: % CT item 8 adjusted by %, correct association and no counter adjustment',
            v_test_number, v_transaction_type, v_expected_amount;
    END LOOP;

    --------------------------------------------------------------------
    -- TEST 03: Existing unassociated CT item 8 is updated, not duplicated.
    -- The common procedure permits matching NULL association fields.
    --------------------------------------------------------------------
    INSERT INTO control_totals (
        control_total_id, business_unit_id, item_number, amount,
        associated_record_type, associated_record_id,
        ct_report_instance_id, qe_report_instance_id
    ) VALUES (
        nextval('control_total_id_seq'), v_bu_id, 8, 100.00,
        NULL, NULL, NULL, NULL
    ) RETURNING control_total_id INTO v_existing_ct_id;

    CALL p_reverse_suspense_function(
        pi_suspense_item_id      => v_item_id + 5,
        pi_suspense_item_version => 1,
        pi_posted_by             => 'PO11657_TEST',
        pi_posted_by_name        => 'PO-11657 Unit Test',
        pi_is_dishonoured_cheque => FALSE
    );

    SELECT suspense_transaction_id INTO STRICT v_reversal_id
      FROM suspense_transactions
     WHERE suspense_item_id = v_item_id + 5 AND transaction_type = 'RV';

    SELECT COUNT(*), SUM(ct.amount) INTO v_count, v_actual_amount
      FROM control_totals ct
     WHERE ct.control_total_id = v_existing_ct_id
       AND ct.business_unit_id = v_bu_id
       AND ct.item_number = 8
       AND ct.associated_record_type = 'suspense_transactions'
       AND ct.associated_record_id::TEXT = v_reversal_id::TEXT;
    IF v_count <> 1 OR v_actual_amount IS DISTINCT FROM 60.00 THEN
        RAISE EXCEPTION 'TEST 03 FAILED: Expected existing CT to become 60.00; count %, amount %',
            v_count, v_actual_amount;
    END IF;

    SELECT COUNT(*) INTO v_count FROM control_totals WHERE business_unit_id = v_bu_id;
    IF v_count <> 3 THEN
        RAISE EXCEPTION 'TEST 03 FAILED: Unexpected duplicate or additional control totals';
    END IF;
    RAISE NOTICE 'TEST 03 PASSED: Existing CT item 8 updated from 100.00 to 60.00';

    --------------------------------------------------------------------
    -- TESTS 04-06: Stale version, negative and zero balance.
    -- Compare all control totals and report entries for the isolated BU
    -- before/after each failed call to detect inserts, updates or deletes.
    --------------------------------------------------------------------
    FOR v_test_number IN 4..6 LOOP
        v_test_id := v_item_id + v_test_number - 2;
        v_expected_code := CASE WHEN v_test_number = 4 THEN 'P0001' ELSE 'P4006' END;
        v_expected_detail := CASE WHEN v_test_number = 4
            THEN 'p_reverse_suspense_function: suspense item version mismatch'
            ELSE 'p_reverse_suspense_function: suspense item balance must be greater than zero' END;
        v_expected_amount := CASE v_test_number WHEN 4 THEN 50.00 WHEN 5 THEN -10.00 ELSE 0.00 END;

        SELECT COALESCE(jsonb_agg(to_jsonb(ct) ORDER BY ct.control_total_id), '[]'::JSONB)
          INTO v_control_totals_before FROM control_totals ct WHERE ct.business_unit_id = v_bu_id;
        SELECT COALESCE(jsonb_agg(to_jsonb(re) ORDER BY re.report_entry_id), '[]'::JSONB)
          INTO v_reports_before FROM report_entries re WHERE re.business_unit_id = v_bu_id;

        v_failed := FALSE;
        BEGIN
            CALL p_reverse_suspense_function(
                pi_suspense_item_id      => v_test_id,
                pi_suspense_item_version => CASE WHEN v_test_number = 4 THEN 999 ELSE 1 END,
                pi_posted_by             => 'PO11657_TEST',
                pi_posted_by_name        => 'PO-11657 Unit Test',
                pi_is_dishonoured_cheque => FALSE
            );
        EXCEPTION WHEN OTHERS THEN
            GET STACKED DIAGNOSTICS v_detail = PG_EXCEPTION_DETAIL;
            IF SQLSTATE = v_expected_code AND v_detail = v_expected_detail THEN
                v_failed := TRUE;
            ELSE
                RAISE;
            END IF;
        END;

        IF NOT v_failed THEN
            RAISE EXCEPTION 'TEST % FAILED: Expected SQLSTATE %', v_test_number, v_expected_code;
        END IF;

        SELECT COALESCE(jsonb_agg(to_jsonb(ct) ORDER BY ct.control_total_id), '[]'::JSONB)
          INTO v_control_totals_after FROM control_totals ct WHERE ct.business_unit_id = v_bu_id;
        SELECT COALESCE(jsonb_agg(to_jsonb(re) ORDER BY re.report_entry_id), '[]'::JSONB)
          INTO v_reports_after FROM report_entries re WHERE re.business_unit_id = v_bu_id;

        IF v_control_totals_after IS DISTINCT FROM v_control_totals_before
           OR v_reports_after IS DISTINCT FROM v_reports_before THEN
            RAISE EXCEPTION 'TEST % FAILED: Control totals or report entries changed', v_test_number;
        END IF;

        SELECT COUNT(*) INTO v_count FROM suspense_transactions
         WHERE suspense_item_id = v_test_id AND transaction_type IN ('RV', 'DQ');
        SELECT COALESCE(SUM(amount), 0) INTO v_balance
          FROM suspense_transactions WHERE suspense_item_id = v_test_id;
        SELECT version_number INTO STRICT v_version FROM suspense_items WHERE suspense_item_id = v_test_id;
        IF v_count <> 0 OR v_balance IS DISTINCT FROM v_expected_amount OR v_version IS DISTINCT FROM 1 THEN
            RAISE EXCEPTION 'TEST % FAILED: Failed reversal changed suspense data', v_test_number;
        END IF;
        RAISE NOTICE 'TEST % PASSED: % rejected; control totals, report entries and suspense data unchanged',
            v_test_number, v_expected_code;
    END LOOP;

    RAISE NOTICE 'PO-11657: ALL 6 UNIT TESTS PASSED';
END;
$test$;

ROLLBACK;
