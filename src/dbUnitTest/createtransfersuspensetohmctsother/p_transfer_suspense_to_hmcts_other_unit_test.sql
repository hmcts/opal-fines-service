/**
* OPAL Program
*
* MODULE      : p_transfer_suspense_to_hmcts_other_unit_test.sql
*
* DESCRIPTION : Regression tests for PO-10349 and PO-11656 using newly
*               created suspense fixtures and transaction-safe rollback.
*               Verify control total adjustments and transaction associations.
*
* PARAMETERS  : None - fixtures are created within this test transaction
*
* VERSION HISTORY:
*
* Date          Author       Version     Nature of Change
* ----------    -------      --------    --------------------------------------------------------
* 18/11/2026    I Chandio    1.0         PO-10349 Add isolated transfer procedure unit tests
* 15/12/2026    I Chandio    1.1         PO-11656 Verify control totals and rollback
*
**/

BEGIN;

DO $$
DECLARE
    c_no_cf_bu_id                 CONSTANT business_units.business_unit_id%TYPE := 30000;
    c_no_cf_account_id            CONSTANT suspense_accounts.suspense_account_id%TYPE := 9900000000594950;
    c_positive_item_id            CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594901;
    c_negative_item_id            CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594902;
    c_zero_item_id                CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594903;
    c_stale_item_id               CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594904;
    c_no_cf_item_id               CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594951;
    c_missing_item_id             CONSTANT suspense_items.suspense_item_id%TYPE := 9900000000594999;
    c_transfer_bu_id              CONSTANT business_units.business_unit_id%TYPE := 30001;
    c_transfer_account_id         CONSTANT suspense_accounts.suspense_account_id%TYPE := 9900000000594952;
    c_cf_creditor_id              CONSTANT creditor_accounts.creditor_account_id%TYPE := 9900000000594953;
    v_bu_type                     business_units.business_unit_type%TYPE;
    v_transaction_id              suspense_transactions.suspense_transaction_id%TYPE;
    v_xp_id                       suspense_transactions.suspense_transaction_id%TYPE;
    v_xfer_id                     creditor_transactions.creditor_transaction_id%TYPE;
    v_suspense_ct_amount          control_totals.amount%TYPE;
    v_creditor_ct_amount          control_totals.amount%TYPE;
    v_ct_before                   JSONB;
    v_ct_after                    JSONB;
    v_xfer_before                 JSONB;
    v_xfer_after                  JSONB;
    v_initial_xfer                BIGINT;
    v_final_xfer                  BIGINT;
    v_count                       BIGINT;
    v_version                     suspense_items.version_number%TYPE;
    v_balance                     suspense_transactions.amount%TYPE;
    v_detail                      TEXT;
    v_test_count                  INTEGER := 0;
BEGIN
    -- =====================================================================
    -- 1. TEST DATA SETUP
    -- =====================================================================
    -- Do not overwrite data if these test IDs are already in use.
    IF EXISTS (SELECT 1 FROM business_units WHERE business_unit_id IN (c_no_cf_bu_id, c_transfer_bu_id) OR business_unit_code IN ('T656', 'T657'))
       OR EXISTS (SELECT 1 FROM suspense_accounts WHERE suspense_account_id IN (c_no_cf_account_id, c_transfer_account_id))
       OR EXISTS (SELECT 1 FROM creditor_accounts WHERE creditor_account_id = c_cf_creditor_id)
       OR EXISTS (
           SELECT 1 FROM suspense_items
           WHERE suspense_item_id IN (c_positive_item_id, c_negative_item_id, c_zero_item_id, c_stale_item_id, c_no_cf_item_id, c_missing_item_id)
              OR suspense_item_number IN (90005901, 90005902, 90005903, 90005904, 90005951)
       ) THEN
        RAISE EXCEPTION 'PO-11656 fixture IDs already in use. Choose unused IDs.';
    END IF;

    -- Select a valid business unit type from the deployed enum, not business data.
    -- Prefer an accounting type if available; otherwise use the first enum value.
    SELECT e INTO STRICT v_bu_type
    FROM unnest(enum_range(NULL::t_business_unit_type_enum)) AS t(e)
    ORDER BY (e::TEXT ILIKE '%account%') DESC, e
    LIMIT 1;

    -- Create two independent business units; only the first has a CF creditor.
    INSERT INTO business_units (
        business_unit_id, business_unit_name, business_unit_code,
        business_unit_type, welsh_language
    ) VALUES
        (c_transfer_bu_id, 'PO-11656 Transfer Test', 'T656', v_bu_type, FALSE),
        (c_no_cf_bu_id, 'PO-11656 Missing CF Test', 'T657', v_bu_type, FALSE);

    INSERT INTO suspense_accounts (suspense_account_id, business_unit_id, account_number)
    VALUES
        (c_transfer_account_id, c_transfer_bu_id, 'T656-SUSP'),
        (c_no_cf_account_id, c_no_cf_bu_id, 'T657-SUSP');

    INSERT INTO creditor_accounts (
        creditor_account_id, business_unit_id, account_number,
        creditor_account_type, prosecution_service, repayment,
        hold_payout, pay_by_bacs, version_number
    ) VALUES (
        c_cf_creditor_id, c_transfer_bu_id, 'T656-CF',
        'CF', FALSE, FALSE, FALSE, FALSE, 1
    );

    -- The fresh BU has no control totals: verify the insert path, not an update
    -- of a pre-existing unassociated control total.
    IF EXISTS (SELECT 1 FROM control_totals WHERE business_unit_id IN (c_transfer_bu_id, c_no_cf_bu_id)) THEN
        RAISE EXCEPTION 'PO-11656 fixture error: unexpected existing control totals';
    END IF;

    RAISE NOTICE 'PO-11656 fixtures: BU %, suspense account %, CF creditor %',
        c_transfer_bu_id, c_transfer_account_id, c_cf_creditor_id;

    -- Create all five suspense items before inserting their transactions.
    -- The zero-balance item has no transactions; the stale item starts at version 2.
    INSERT INTO suspense_items (
        suspense_item_id, suspense_account_id, suspense_item_number,
        suspense_item_type, created_date, version_number
    ) VALUES
        (c_positive_item_id, c_transfer_account_id, 90005901, 'CF', clock_timestamp(), 1),
        (c_negative_item_id, c_transfer_account_id, 90005902, 'CF', clock_timestamp(), 1),
        (c_zero_item_id,     c_transfer_account_id, 90005903, 'CF', clock_timestamp(), 1),
        (c_stale_item_id,    c_transfer_account_id, 90005904, 'CF', clock_timestamp(), 2),
        (c_no_cf_item_id,    c_no_cf_account_id,     90005951, 'CF', clock_timestamp(), 1);

    -- Opening balances for the four funded items. No transaction for c_zero_item_id.
    CALL p_insert_suspense_transactions_common(
        pi_suspense_item_id => c_positive_item_id,
        pi_posted_date => clock_timestamp()::TIMESTAMP,
        posted_by => 'opal-test',
        posted_by_name => 'OPAL Test User',
        pi_transaction_type => 'IN',
        pi_amount => 150.00,
        pi_associated_record_type => NULL,
        pi_associated_record_id => NULL,
        pi_text => 'PO-10349 positive fixture',
        pi_reversed => NULL,
        po_suspense_transaction_id => v_transaction_id
    );
    CALL p_insert_suspense_transactions_common(
        pi_suspense_item_id => c_negative_item_id,
        pi_posted_date => clock_timestamp()::TIMESTAMP,
        posted_by => 'opal-test',
        posted_by_name => 'OPAL Test User',
        pi_transaction_type => 'IN',
        pi_amount => -50.00,
        pi_associated_record_type => NULL,
        pi_associated_record_id => NULL,
        pi_text => 'PO-10349 negative fixture',
        pi_reversed => NULL,
        po_suspense_transaction_id => v_transaction_id
    );
    CALL p_insert_suspense_transactions_common(
        pi_suspense_item_id => c_stale_item_id,
        pi_posted_date => clock_timestamp()::TIMESTAMP,
        posted_by => 'opal-test',
        posted_by_name => 'OPAL Test User',
        pi_transaction_type => 'IN',
        pi_amount => 75.00,
        pi_associated_record_type => NULL,
        pi_associated_record_id => NULL,
        pi_text => 'PO-10349 stale-version fixture',
        pi_reversed => NULL,
        po_suspense_transaction_id => v_transaction_id
    );

    CALL p_insert_suspense_transactions_common(
        pi_suspense_item_id => c_no_cf_item_id,
        pi_posted_date => clock_timestamp()::TIMESTAMP,
        posted_by => 'opal-test',
        posted_by_name => 'OPAL Test User',
        pi_transaction_type => 'IN',
        pi_amount => 100.00,
        pi_associated_record_type => NULL,
        pi_associated_record_id => NULL,
        pi_text => 'PO-10349 missing-CF fixture',
        pi_reversed => NULL,
        po_suspense_transaction_id => v_transaction_id
    );

    IF EXISTS (
        SELECT 1 FROM creditor_accounts WHERE business_unit_id = c_no_cf_bu_id
          AND creditor_account_type = 'CF'
    ) THEN
        RAISE EXCEPTION 'Fixture error: temporary business unit has a CF creditor account.';
    END IF;


    -- =====================================================================
    -- 2. SUCCESSFUL TRANSFER (TEST 01)
    -- =====================================================================
    -- Transfer the full £150 balance and verify the resulting records.
    CALL p_transfer_suspense_to_hmcts_other(
        pi_suspense_item_id => c_positive_item_id,
        pi_suspense_item_version => 1,
        pi_posted_by => 'opal-test',
        pi_posted_by_name => 'OPAL Test User'
    );

    -- Assertions: the item version increases and the suspense balance is zero.
    SELECT si.version_number, COALESCE(SUM(st.amount), 0)
      INTO v_version, v_balance
      FROM suspense_items si
      LEFT JOIN suspense_transactions st ON st.suspense_item_id = si.suspense_item_id
     WHERE si.suspense_item_id = c_positive_item_id
     GROUP BY si.version_number;
    IF v_version IS DISTINCT FROM 2 OR v_balance <> 0 THEN
        RAISE EXCEPTION 'TEST 01 FAILED: version %, balance %', v_version, v_balance;
    END IF;
    SELECT COUNT(*) INTO v_count FROM suspense_transactions
    WHERE suspense_item_id = c_positive_item_id AND transaction_type = 'XP' AND amount = -150.00;
    IF v_count <> 1 THEN
        RAISE EXCEPTION 'TEST 01 FAILED: missing XP';
    END IF;
    SELECT COUNT(*) INTO v_count
    FROM creditor_transactions ct
    JOIN suspense_transactions st
      ON ct.associated_record_id = st.suspense_transaction_id::VARCHAR
    WHERE st.suspense_item_id = c_positive_item_id AND st.transaction_type = 'XP'
      AND ct.creditor_account_id = c_cf_creditor_id AND ct.transaction_type = 'XFER'
      AND ct.transaction_amount = 150.00
      AND ct.associated_record_type = 'suspense_transactions';
    IF v_count <> 1 THEN
        RAISE EXCEPTION 'TEST 01 FAILED: missing XFER';
    END IF;
    RAISE NOTICE 'TEST 01 PASS: Positive balance, XP, XFER, zero remainder and version increment';
    v_test_count := v_test_count + 1;

    SELECT COUNT(*) INTO v_count FROM control_totals WHERE business_unit_id = c_transfer_bu_id;
    IF v_count <> 2 THEN
        RAISE EXCEPTION 'TEST 01 FAILED: expected exactly two control total rows, found %', v_count;
    END IF;

    -- Save the full rows, not just counts: a failed transfer must not change
    -- an existing amount or transaction association either.
    -- Snapshot control totals and creditor records after the successful transfer.
    -- Subsequent rejected calls must leave these records unchanged.
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_ct_before FROM control_totals c WHERE c.business_unit_id IN (c_transfer_bu_id, c_no_cf_bu_id);
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_xfer_before FROM creditor_transactions c WHERE c.creditor_account_id = c_cf_creditor_id;


    -- =====================================================================
    -- 3. REJECTED TRANSFERS (TESTS 02 - 10)
    -- =====================================================================
    -- Each expected error is caught locally. An unexpected error or a call
    -- that succeeds when it should fail stops the test.

    -- TEST 02: stale version must abort and leave original balance/transactions.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_stale_item_id,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION USING ERRCODE = 'P9999', MESSAGE = 'TEST 02 FAILED: stale version accepted';
    EXCEPTION
        WHEN SQLSTATE 'P0001' THEN
        GET STACKED DIAGNOSTICS v_detail = PG_EXCEPTION_DETAIL;
        IF COALESCE(v_detail, '') NOT LIKE 'p_transfer_suspense_to_hmcts_other:%version update affected no rows.%' THEN
            RAISE EXCEPTION 'TEST 02 FAILED: unexpected concurrency DETAIL: %', v_detail;
        END IF;
    END;
    SELECT version_number INTO v_version FROM suspense_items WHERE suspense_item_id = c_stale_item_id;
    SELECT COALESCE(SUM(amount), 0) INTO v_balance FROM suspense_transactions WHERE suspense_item_id = c_stale_item_id;
    SELECT COUNT(*) INTO v_count FROM suspense_transactions WHERE suspense_item_id = c_stale_item_id AND transaction_type = 'XP';
    IF v_version IS DISTINCT FROM 2 OR v_balance <> 75 OR v_count <> 0 THEN
        RAISE EXCEPTION 'TEST 02 FAILED: incomplete rollback';
    END IF;
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_ct_after FROM control_totals c WHERE c.business_unit_id IN (c_transfer_bu_id, c_no_cf_bu_id);
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_xfer_after FROM creditor_transactions c WHERE c.creditor_account_id = c_cf_creditor_id;
    IF v_ct_after IS DISTINCT FROM v_ct_before OR v_xfer_after IS DISTINCT FROM v_xfer_before THEN
        RAISE EXCEPTION 'TEST 02 FAILED: control totals or creditor transactions changed';
    END IF;
    RAISE NOTICE 'TEST 02 PASS: Stale version P0001; XP, XFER and control totals rolled back';
    v_test_count := v_test_count + 1;


    -- TEST 03: negative balance must be rejected (P4105).
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_negative_item_id,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 03 FAILED: negative balance accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4105' THEN
        GET STACKED DIAGNOSTICS v_detail = PG_EXCEPTION_DETAIL;
        IF COALESCE(v_detail, '') NOT LIKE 'p_transfer_suspense_to_hmcts_other:%' THEN
            RAISE EXCEPTION 'TEST 03 FAILED: DETAIL missing';
        END IF;
    END;
    RAISE NOTICE 'TEST 03 PASS: Negative balance rejected (P4105)';
    v_test_count := v_test_count + 1;

    -- TEST 04: zero balance must now be rejected (changed from old PO-10349).
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_zero_item_id,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 04 FAILED: zero balance accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4105' THEN
        GET STACKED DIAGNOSTICS v_detail = PG_EXCEPTION_DETAIL;
        IF COALESCE(v_detail, '') NOT LIKE 'p_transfer_suspense_to_hmcts_other:%' THEN
            RAISE EXCEPTION 'TEST 04 FAILED: DETAIL missing';
        END IF;
    END;
    RAISE NOTICE 'TEST 04 PASS: Zero balance rejected (P4105)';
    v_test_count := v_test_count + 1;

    -- TEST 05: null item ID validation.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => NULL::BIGINT,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 05 FAILED: NULL item ID accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4101' THEN
            NULL;
    END;
    RAISE NOTICE 'TEST 05 PASS: NULL item ID rejected (P4101)';
    v_test_count := v_test_count + 1;

    -- TEST 06: null version validation.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_stale_item_id,
            pi_suspense_item_version => NULL::BIGINT,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 06 FAILED: NULL version accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4102' THEN
            NULL;
    END;
    RAISE NOTICE 'TEST 06 PASS: NULL version rejected (P4102)';
    v_test_count := v_test_count + 1;

    -- TEST 07: missing posting user validation.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_stale_item_id,
            pi_suspense_item_version => 2,
            pi_posted_by => NULL::VARCHAR,
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 07 FAILED: NULL posted-by accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4103' THEN
            NULL;
    END;
    RAISE NOTICE 'TEST 07 PASS: NULL posted-by rejected (P4103)';
    v_test_count := v_test_count + 1;

    -- TEST 08: missing posting name validation.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_stale_item_id,
            pi_suspense_item_version => 2,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => ' '::VARCHAR
        );
        RAISE EXCEPTION 'TEST 08 FAILED: blank posted-by name accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4104' THEN
            NULL;
    END;
    RAISE NOTICE 'TEST 08 PASS: Blank posted-by name rejected (P4104)';
    v_test_count := v_test_count + 1;

    -- TEST 09: missing CF creditor must raise P0002; verify rollback.
    SELECT COUNT(*) INTO v_initial_xfer FROM creditor_transactions WHERE creditor_account_id = c_cf_creditor_id AND transaction_type = 'XFER';
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_no_cf_item_id,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 09 FAILED: missing CF accepted';
    EXCEPTION
        WHEN SQLSTATE 'P0002' THEN
            NULL;
    END;
    SELECT COUNT(*) INTO v_count FROM suspense_transactions
    WHERE suspense_item_id = c_no_cf_item_id AND transaction_type = 'XP';
    SELECT COUNT(*) INTO v_final_xfer FROM creditor_transactions WHERE creditor_account_id = c_cf_creditor_id AND transaction_type = 'XFER';
    SELECT version_number INTO v_version FROM suspense_items WHERE suspense_item_id = c_no_cf_item_id;
    SELECT COALESCE(SUM(amount), 0) INTO v_balance
    FROM suspense_transactions WHERE suspense_item_id = c_no_cf_item_id;
    IF v_count <> 0 OR v_initial_xfer <> v_final_xfer
       OR v_version IS DISTINCT FROM 1 OR v_balance <> 100 THEN
        RAISE EXCEPTION 'TEST 09 FAILED: missing-CF rollback verification';
    END IF;
    RAISE NOTICE 'TEST 09 PASS: Missing CF rejected (P0002); all attempted writes rolled back';
    v_test_count := v_test_count + 1;

    -- TEST 10: missing suspense item must raise explicit P4106 validation.
    BEGIN
        CALL p_transfer_suspense_to_hmcts_other(
            pi_suspense_item_id => c_missing_item_id,
            pi_suspense_item_version => 1,
            pi_posted_by => 'opal-test',
            pi_posted_by_name => 'OPAL Test User'
        );
        RAISE EXCEPTION 'TEST 10 FAILED: nonexistent suspense item accepted';
    EXCEPTION
        WHEN SQLSTATE 'P4106' THEN
            NULL;
    END;
    RAISE NOTICE 'TEST 10 PASS: Missing suspense item rejected (P4106)';
    v_test_count := v_test_count + 1;


    -- =====================================================================
    -- 4. DATA AND CONTROL TOTAL ASSERTIONS (TESTS 11 - 18)
    -- =====================================================================
    -- TEST 11: ensure negative-balance failure has not generated an XP.
    SELECT COUNT(*) INTO v_count FROM suspense_transactions
    WHERE suspense_item_id = c_negative_item_id AND transaction_type = 'XP';
    SELECT COALESCE(SUM(amount), 0) INTO v_balance
    FROM suspense_transactions WHERE suspense_item_id = c_negative_item_id;
    IF v_count <> 0 OR v_balance <> -50 THEN
        RAISE EXCEPTION 'TEST 11 FAILED: negative-balance fixture altered';
    END IF;
    RAISE NOTICE 'TEST 11 PASS: Negative-balance fixture unchanged';
    v_test_count := v_test_count + 1;

    -- TEST 12: ensure zero-balance failure has not generated an XP.
    SELECT COUNT(*) INTO v_count FROM suspense_transactions
    WHERE suspense_item_id = c_zero_item_id AND transaction_type = 'XP';
    IF v_count <> 0 THEN
        RAISE EXCEPTION 'TEST 12 FAILED: zero-balance XP exists';
    END IF;
    RAISE NOTICE 'TEST 12 PASS: Zero-balance fixture unchanged';
    v_test_count := v_test_count + 1;

    -- Locate the exact transactions generated by TEST 01.
    SELECT suspense_transaction_id INTO STRICT v_xp_id
    FROM suspense_transactions
    WHERE suspense_item_id = c_positive_item_id AND transaction_type = 'XP';

    SELECT creditor_transaction_id INTO STRICT v_xfer_id
    FROM creditor_transactions
    WHERE creditor_account_id = c_cf_creditor_id AND transaction_type = 'XFER'
      AND associated_record_type = 'suspense_transactions'
      AND associated_record_id = v_xp_id::VARCHAR;

    -- TEST 13: negative suspense control total adjustment.
    SELECT COUNT(*), SUM(amount) INTO v_count, v_suspense_ct_amount
    FROM control_totals
    WHERE business_unit_id = c_transfer_bu_id
      AND item_number = 90 AND associated_record_type = 'suspense_transactions'
      AND associated_record_id = v_xp_id::VARCHAR;
    IF v_count <> 1 OR v_suspense_ct_amount IS DISTINCT FROM -150.00 THEN
        RAISE EXCEPTION 'TEST 13 FAILED: item 90 count %, amount %', v_count, v_suspense_ct_amount;
    END IF;
    RAISE NOTICE 'TEST 13 PASS: CT item 90 adjustment -150.00';
    v_test_count := v_test_count + 1;

    -- TEST 14: positive creditor control total adjustment.
    SELECT COUNT(*), SUM(amount) INTO v_count, v_creditor_ct_amount
    FROM control_totals
    WHERE business_unit_id = c_transfer_bu_id
      AND item_number = 13 AND associated_record_type = 'creditor_transactions'
      AND associated_record_id = v_xfer_id::VARCHAR;
    IF v_count <> 1 OR v_creditor_ct_amount IS DISTINCT FROM 150.00 THEN
        RAISE EXCEPTION 'TEST 14 FAILED: item 13 count %, amount %', v_count, v_creditor_ct_amount;
    END IF;
    RAISE NOTICE 'TEST 14 PASS: CT item 13 adjustment +150.00';
    v_test_count := v_test_count + 1;

    -- TEST 15: suspense control total belongs to the correct business unit.
    SELECT COUNT(*) INTO v_count FROM control_totals
    WHERE business_unit_id = c_transfer_bu_id AND item_number = 90 AND amount = -150.00
      AND associated_record_type = 'suspense_transactions'
      AND associated_record_id = v_xp_id::VARCHAR;
    IF v_count <> 1 THEN
        RAISE EXCEPTION 'TEST 15 FAILED: incorrect BU or XP association';
    END IF;
    RAISE NOTICE 'TEST 15 PASS: BU % and XP transaction association', c_transfer_bu_id;
    v_test_count := v_test_count + 1;

    -- TEST 16: creditor control total belongs to the correct business unit.
    SELECT COUNT(*) INTO v_count FROM control_totals
    WHERE business_unit_id = c_transfer_bu_id AND item_number = 13 AND amount = 150.00
      AND associated_record_type = 'creditor_transactions'
      AND associated_record_id = v_xfer_id::VARCHAR;
    IF v_count <> 1 THEN
        RAISE EXCEPTION 'TEST 16 FAILED: incorrect BU or XFER association';
    END IF;
    RAISE NOTICE 'TEST 16 PASS: BU % and XFER transaction association', c_transfer_bu_id;
    v_test_count := v_test_count + 1;

    -- TEST 17: the two transfer adjustments must net to zero.
    IF (v_suspense_ct_amount + v_creditor_ct_amount) IS DISTINCT FROM 0.00 THEN
        RAISE EXCEPTION 'TEST 17 FAILED: net adjustment %', v_suspense_ct_amount + v_creditor_ct_amount;
    END IF;
    RAISE NOTICE 'TEST 17 PASS: Net control total adjustment 0.00';
    v_test_count := v_test_count + 1;

    -- TEST 18: no additional control totals after all rejected transfers.
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_ct_after FROM control_totals c WHERE c.business_unit_id IN (c_transfer_bu_id, c_no_cf_bu_id);
    SELECT COALESCE(jsonb_agg(to_jsonb(c) ORDER BY to_jsonb(c)), '[]'::JSONB)
      INTO v_xfer_after FROM creditor_transactions c WHERE c.creditor_account_id = c_cf_creditor_id;
    IF v_ct_after IS DISTINCT FROM v_ct_before OR v_xfer_after IS DISTINCT FROM v_xfer_before THEN
        RAISE EXCEPTION 'TEST 18 FAILED: rejected transfers changed control totals or creditor records';
    END IF;
    RAISE NOTICE 'TEST 18 PASS: Rejected transfers did not change control totals or creditor records';
    v_test_count := v_test_count + 1;


    -- =====================================================================
    -- 5. TEST SUMMARY AND CLEANUP
    -- =====================================================================
    RAISE NOTICE 'PO-11656: % tests passed (all fixture changes will be rolled back)', v_test_count;
END;
$$;

-- Remove all data created by this test. Sequence values are not rolled back.
ROLLBACK;
