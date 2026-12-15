/**
* CGI OPAL Program
*
* MODULE      : p_create_defendant_transaction_unit_tests.sql
*
* DESCRIPTION : Unit tests for p_create_defendant_transaction on disposable PostgreSQL.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 14/12/2026    P Brumby       1.0         PO-12500 - Test p_create_defendant_transaction
*
**/

-- DB-04 (V1_422, PO-12500; fresh and upgrade): installed procedure and OUT contract,
-- one linked WRTOFF row per call, full detail preservation, posting timestamp and sequence allocation,
-- typed failures without payloads, caller-owned rollback, and fixture cleanup.
-- The PO-12493 widening (V1_420) must be in the disposable target Flyway history.
\set ON_ERROR_STOP on
\timing
BEGIN;
SET LOCAL plpgsql.check_asserts = on;
SET LOCAL TIME ZONE 'Pacific/Auckland';

----------------------------------------------------------------------------------------------------------------------
-- Test setup
----------------------------------------------------------------------------------------------------------------------
DO $$
BEGIN
    RAISE NOTICE '=== Setting up test data ===';

    INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
    VALUES (9250, 'PO-12500 Unit Tests', 'U250', 'Accounting Division');

    INSERT INTO creditor_accounts (
        creditor_account_id, business_unit_id, account_number, creditor_account_type,
        prosecution_service, repayment, hold_payout, pay_by_bacs
    )
    VALUES (9999001250000, 9250, 'UT12500-CREDITOR', 'CF', FALSE, FALSE, FALSE, FALSE);

    INSERT INTO defendant_accounts (
        defendant_account_id, business_unit_id, account_number, amount_imposed,
        amount_paid, account_balance, account_status, account_type, version_number
    )
    VALUES
        (9999001250001, 9250, 'UT12500-DEFENDANT-A', -150.00, 0.00, -150.00, 'L', 'Fine', 1),
        (9999001250002, 9250, 'UT12500-DEFENDANT-B', -25.00, 0.00, -25.00, 'L', 'Fine', 1);

    INSERT INTO results (
        result_id, result_title, result_type, active, imposition, imposition_category,
        imposition_allocation_priority, imposition_accruing, imposition_creditor,
        enforcement, enforcement_override, further_enforcement_warn,
        further_enforcement_disallow, enforcement_hold, requires_enforcer,
        generates_hearing, generates_warrant, collection_order, extend_ttp_disallow,
        extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies, manual_enforcement
    )
    VALUES (
        'U12500', 'PO-12500 Unit Test Result', 'Result', TRUE, TRUE, 'Fines',
        1, FALSE, 'CF', FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE,
        FALSE, FALSE, FALSE, FALSE, FALSE
    );

    INSERT INTO impositions (
        imposition_id, defendant_account_id, posted_date, result_id,
        imposed_amount, paid_amount, creditor_account_id, completed
    )
    VALUES
        (9999001250011, 9999001250001, TIMESTAMP '2026-01-01 00:00:00', 'U12500',
            -100.00, 0.00, 9999001250000, FALSE),
        (9999001250012, 9999001250001, TIMESTAMP '2026-01-01 00:00:00', 'U12500',
            -50.00, 0.00, 9999001250000, FALSE),
        (9999001250013, 9999001250002, TIMESTAMP '2026-01-01 00:00:00', 'U12500',
            -25.00, 0.00, 9999001250000, FALSE);
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Tests 1–2: installed contract and full/partial write-off transactions
----------------------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    v_case           RECORD;
    v_transaction    defendant_transactions%ROWTYPE;
    v_transaction_id BIGINT;
    v_previous_id    BIGINT := 0;
    v_count          BIGINT;
    v_before         TIMESTAMP;
    v_after          TIMESTAMP;
    v_details        VARCHAR := ' ' || REPEAT('é', 98) || ' ';
BEGIN
    ASSERT EXISTS (
        SELECT 1
        FROM pg_proc
        WHERE oid = TO_REGPROCEDURE(
            'p_create_defendant_transaction(bigint,bigint,numeric,varchar,varchar,varchar,varchar)'
        )
          AND prokind = 'p'
          AND proargmodes = ARRAY['i','i','i','i','i','i','i','o']::"char"[]
          AND proallargtypes[8] = 'bigint'::REGTYPE
          AND OBJ_DESCRIPTION(oid, 'pg_proc') IS NOT NULL
          AND proargnames = ARRAY[
              'pi_defendant_account_id', 'pi_imposition_id', 'pi_write_off_amount', 'pi_write_off_code_id',
              'pi_write_off_reason_details', 'pi_posted_by', 'pi_posted_by_name', 'po_defendant_transaction_id'
          ]
    ), 'Procedure must expose the named IN parameters, bigint OUT parameter and description';

    FOR v_case IN
        SELECT * FROM (VALUES
            (1, 'Full', 9999001250011, 100.00, 'JCAM-A'),
            (2, 'Partial', 9999001250012, 12.34, 'OTHERS')
        ) AS c(test_order, label, imposition_id, amount, reason)
        ORDER BY test_order
    LOOP
        RAISE NOTICE '=== TEST %: % write-off ===', v_case.test_order, v_case.label;

        SELECT COUNT(*) INTO v_count FROM defendant_transactions;

        v_before := CLOCK_TIMESTAMP()::TIMESTAMP;
        CALL p_create_defendant_transaction(
            pi_defendant_account_id => 9999001250001,
            pi_imposition_id => v_case.imposition_id,
            pi_write_off_amount => v_case.amount,
            pi_write_off_code_id => v_case.reason,
            pi_write_off_reason_details => v_details,
            pi_posted_by => 'UT12500',
            pi_posted_by_name => 'Unit Test User',
            po_defendant_transaction_id => v_transaction_id
        );
        v_after := CLOCK_TIMESTAMP()::TIMESTAMP;

        SELECT * INTO STRICT v_transaction
        FROM defendant_transactions
        WHERE defendant_transaction_id = v_transaction_id;

        ASSERT (SELECT COUNT(*) FROM defendant_transactions) = v_count + 1, 'Each CALL must insert one row';
        ASSERT v_transaction_id = CURRVAL('defendant_transaction_id_seq')
           AND v_transaction_id > v_previous_id, 'OUT must be the new increasing sequence ID';
        ASSERT v_transaction.defendant_account_id = 9999001250001, 'Transaction must reference the supplied account';
        ASSERT v_transaction.associated_record_type = 'impositions'
           AND v_transaction.associated_record_id = v_case.imposition_id::TEXT, 'Transaction must reference the imposition';
        ASSERT v_transaction.transaction_type = 'WRTOFF', 'Transaction must be WRTOFF';
        ASSERT v_transaction.transaction_amount = v_case.amount, 'Transaction must preserve the amount';
        ASSERT v_transaction.write_off_code::TEXT = v_case.reason, 'Transaction must preserve the selected reason';
        ASSERT v_transaction.text = v_details AND CHAR_LENGTH(v_transaction.text) = 100,
               'Transaction must preserve all 100 characters verbatim';
        ASSERT v_transaction.posted_by = 'UT12500' AND v_transaction.posted_by_name = 'Unit Test User',
               'Transaction must preserve both actor fields';
        ASSERT v_transaction.posted_date BETWEEN v_before AND v_after, 'Posting time must match the session time zone';

        v_previous_id := v_transaction_id;
        RAISE NOTICE 'TEST % PASSED', v_case.test_order;
    END LOOP;
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Tests 3–20: rejected inputs, imposition/account mappings, and column length failures
----------------------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    v_case           RECORD;
    v_transaction_id BIGINT;
    v_message        TEXT;
    v_detail         TEXT;
    v_hint           TEXT;
    v_count          BIGINT;
    v_last_id        BIGINT := CURRVAL('defendant_transaction_id_seq');
    v_account        CONSTANT BIGINT := 9999001250001;
    v_imposition     CONSTANT BIGINT := 9999001250011;
    v_details        CONSTANT VARCHAR := 'SYNTHETIC-DETAIL-12500';
    v_actor          CONSTANT VARCHAR := 'UT12500-ACTOR';
    v_name           CONSTANT VARCHAR := 'UT12500-NAME';
    v_required       CONSTANT TEXT := 'required write-off input is missing';
    v_pairing        CONSTANT TEXT := 'imposition does not belong to the supplied account';
    v_amount         CONSTANT TEXT := 'write-off amount must be positive and fit in whole pence';
    v_insert_failed  CONSTANT TEXT := 'write-off transaction insert failed';
BEGIN
    SELECT COUNT(*) INTO v_count FROM defendant_transactions;

    FOR v_case IN
        SELECT * FROM (VALUES
            (3, 'missing account', NULL, v_imposition, 7.89, 'JCAM-A', v_details, v_actor, v_name, 'P5101', v_required),
            (4, 'missing imposition', v_account, NULL, 7.89, 'JCAM-A', v_details, v_actor, v_name, 'P5101', v_required),
            (5, 'missing amount', v_account, v_imposition, NULL, 'JCAM-A', v_details, v_actor, v_name, 'P5101', v_required),
            (6, 'missing reason', v_account, v_imposition, 7.89, NULL, v_details, v_actor, v_name, 'P5101', v_required),
            (7, 'blank details', v_account, v_imposition, 7.89, 'JCAM-A', ' ', v_actor, v_name, 'P5101', v_required),
            (8, 'missing actor', v_account, v_imposition, 7.89, 'JCAM-A', v_details, NULL, v_name, 'P5101', v_required),
            (9, 'missing actor name', v_account, v_imposition, 7.89, 'JCAM-A', v_details, v_actor, NULL, 'P5101', v_required),
            (10, 'unknown imposition', v_account, 9999001250099, 7.89, 'JCAM-A', v_details, v_actor, v_name, 'P5105', v_pairing),
            (11, 'wrong account', v_account, 9999001250013, 7.89, 'JCAM-A', v_details, v_actor, v_name, 'P5105', v_pairing),
            (12, 'zero amount', v_account, v_imposition, 0, 'JCAM-A', v_details, v_actor, v_name, 'P5102', v_amount),
            (13, 'negative amount', v_account, v_imposition, -7.89, 'JCAM-A', v_details, v_actor, v_name, 'P5102', v_amount),
            (14, 'fractional penny', v_account, v_imposition, 7.891, 'JCAM-A', v_details, v_actor, v_name, 'P5102', v_amount),
            (15, 'amount overflow', v_account, v_imposition, 10000000000000000, 'JCAM-A', v_details, v_actor, v_name, 'P5102', v_amount),
            (16, 'non-finite amount', v_account, v_imposition, 'NaN'::NUMERIC, 'JCAM-A', v_details, v_actor, v_name, 'P5102', v_amount),
            (17, 'unknown reason', v_account, v_imposition, 7.89, 'UTX-12500', v_details, v_actor, v_name,
                'P5104', 'write-off reason cannot be stored'),
            (18, 'overlength details', v_account, v_imposition, 7.89, 'JCAM-A', REPEAT('é', 101), v_actor, v_name, '22001', v_insert_failed),
            (19, 'overlength actor', v_account, v_imposition, 7.89, 'JCAM-A', v_details, REPEAT('x', 21), v_name, '22001', v_insert_failed),
            (20, 'overlength actor name', v_account, v_imposition, 7.89, 'JCAM-A', v_details, v_actor, REPEAT('x', 101), '22001', v_insert_failed)
        ) AS c(test_order, label, account_id, imposition_id, amount, reason, details, actor, actor_name, state, message)
        ORDER BY test_order
    LOOP
        RAISE NOTICE '=== TEST %: % ===', v_case.test_order, v_case.label;

        BEGIN
            CALL p_create_defendant_transaction(
                pi_defendant_account_id => v_case.account_id,
                pi_imposition_id => v_case.imposition_id,
                pi_write_off_amount => v_case.amount,
                pi_write_off_code_id => v_case.reason,
                pi_write_off_reason_details => v_case.details,
                pi_posted_by => v_case.actor,
                pi_posted_by_name => v_case.actor_name,
                po_defendant_transaction_id => v_transaction_id
            );
            RAISE EXCEPTION 'Expected PO-12500 call to fail';
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS
                    v_message = MESSAGE_TEXT, v_detail = PG_EXCEPTION_DETAIL, v_hint = PG_EXCEPTION_HINT;

                ASSERT SQLSTATE = v_case.state, FORMAT('Unexpected SQLSTATE for %s', v_case.label);
                ASSERT v_message = 'p_create_defendant_transaction: ' || v_case.message,
                       FORMAT('Unexpected message for %s', v_case.label);
                ASSERT v_detail = '' AND v_hint = '', 'Failure diagnostics must omit raw data';
        END;

        ASSERT (SELECT COUNT(*) FROM defendant_transactions) = v_count, 'Rejected calls must not insert a row';
        -- Native column errors can occur after the insert allocates a sequence ID.
        IF v_case.state <> '22001' THEN
            ASSERT CURRVAL('defendant_transaction_id_seq') = v_last_id,
                   'Input and pairing failures must not consume a sequence ID';
        END IF;
        RAISE NOTICE 'TEST % PASSED', v_case.test_order;
    END LOOP;
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test 21: safe persistence error and caller rollback
----------------------------------------------------------------------------------------------------------------------
ALTER TABLE defendant_transactions ADD CONSTRAINT po12500_test_insert_failure
    CHECK (defendant_account_id <> 9999001250001 OR transaction_amount <> 9274.61) NOT VALID;

DO $$
DECLARE
    v_transaction_id BIGINT;
    v_count          BIGINT;
    v_message        TEXT;
    v_detail         TEXT;
    v_hint           TEXT;
    v_context        TEXT;
    v_account        CONSTANT BIGINT := 9999001250001;
    v_imposition     CONSTANT BIGINT := 9999001250011;
    v_fail_amount    CONSTANT NUMERIC := 9274.61;
    v_details        CONSTANT VARCHAR := 'ROLLBACK-DETAIL-12500';
    v_actor          CONSTANT VARCHAR := 'UT12500-ROLLBACK';
    v_name           CONSTANT VARCHAR := 'UT12500-ROLLBACK-NAME';
BEGIN
    RAISE NOTICE '=== TEST 21: Safe persistence error and caller rollback ===';

    SELECT COUNT(*) INTO v_count FROM defendant_transactions;

    BEGIN
        CALL p_create_defendant_transaction(
            pi_defendant_account_id => v_account,
            pi_imposition_id => v_imposition,
            pi_write_off_amount => 1.23,
            pi_write_off_code_id => 'JCAM-A',
            pi_write_off_reason_details => v_details,
            pi_posted_by => v_actor,
            pi_posted_by_name => v_name,
            po_defendant_transaction_id => v_transaction_id
        );
        ASSERT (SELECT COUNT(*) FROM defendant_transactions) = v_count + 1, 'Caller must see its first insert';

        CALL p_create_defendant_transaction(
            pi_defendant_account_id => v_account,
            pi_imposition_id => v_imposition,
            pi_write_off_amount => v_fail_amount,
            pi_write_off_code_id => 'JCAM-A',
            pi_write_off_reason_details => v_details,
            pi_posted_by => v_actor,
            pi_posted_by_name => v_name,
            po_defendant_transaction_id => v_transaction_id
        );
        RAISE EXCEPTION 'Expected PO-12500 insert failure';
    EXCEPTION
        WHEN CHECK_VIOLATION THEN
            GET STACKED DIAGNOSTICS v_message = MESSAGE_TEXT, v_detail = PG_EXCEPTION_DETAIL,
                                    v_hint = PG_EXCEPTION_HINT, v_context = PG_EXCEPTION_CONTEXT;

            ASSERT v_message = 'p_create_defendant_transaction: write-off transaction insert failed',
                   'Caller must receive safe insert failure text';
            ASSERT v_detail = '' AND v_hint = '', 'Caller must receive no native CHECK failure detail';
            ASSERT v_context NOT LIKE '%99990012500%' AND v_context NOT LIKE '%9274.61%'
               AND v_context NOT LIKE '%ROLLBACK-DETAIL-12500%' AND v_context NOT LIKE '%UT12500-ROLLBACK%',
                   'Caller context must omit the supplied values';
    END;

    ASSERT (SELECT COUNT(*) FROM defendant_transactions) = v_count, 'Failure must roll back both caller writes';
    RAISE NOTICE 'TEST 21 PASSED';
END $$;

ALTER TABLE defendant_transactions DROP CONSTRAINT po12500_test_insert_failure;

----------------------------------------------------------------------------------------------------------------------
-- Cleanup test data in reverse dependency order
----------------------------------------------------------------------------------------------------------------------
DO $$
BEGIN
    DELETE FROM defendant_transactions
    WHERE defendant_account_id IN (9999001250001, 9999001250002);

    DELETE FROM impositions WHERE imposition_id IN (9999001250011, 9999001250012, 9999001250013);
    DELETE FROM defendant_accounts WHERE defendant_account_id IN (9999001250001, 9999001250002);
    DELETE FROM creditor_accounts WHERE creditor_account_id = 9999001250000;
    DELETE FROM results WHERE result_id = 'U12500';
    DELETE FROM business_units WHERE business_unit_id = 9250;

    RAISE NOTICE 'Cleanup completed';
END $$;

COMMIT;
