\timing
\set ON_ERROR_STOP on

/**
* OPAL Program
*
* MODULE      : f_get_item_num_for_imp_cat_unit_tests_v2.sql
*
* DESCRIPTION : Verify the category-to-item lookup in every implemented context
*               and the NULL fallback for missing or unmapped inputs.
*               Run on a disposable PostgreSQL database. The unmapped category
*               test commits a test-only enum value, which is removed with the database.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    -------------------------------------------------------------
* 10/11/2026    T McCallion     1.0         PO-11116 - Verify MAC mappings and the unmapped category fallback
* 14/12/2026    P Brumby        1.1         PO-12498 - Cover WRITE_OFF and retain MAC and Suspense regressions
*
* Suspense cases and expected values are carried forward from the PO-11202 suite by I Chandio.
**/

SET plpgsql.check_asserts = on;

-- V1_422 / PO-12498 DB-04: the lookup returns the context-specific item
-- without writing business data. Exercise the mappings in a read-only transaction.
BEGIN READ ONLY;

DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_mac t_imp_cat_item_num_context_enum := 'MAC';
BEGIN
    RAISE NOTICE '=== TEST 1 - Context = MAC ===';

    ASSERT f_get_item_num_for_imp_cat('Compensation', v_context_mac) IS NOT DISTINCT FROM 214,
           'Item Number, context MAC, for Compensation should be 214';

    ASSERT f_get_item_num_for_imp_cat('Costs', v_context_mac) IS NOT DISTINCT FROM 213,
           'Item Number, context MAC, for Costs should be 213';

    ASSERT f_get_item_num_for_imp_cat('Court Charge', v_context_mac) IS NOT DISTINCT FROM 805,
           'Item Number, context MAC, for Court Charge should be 805';

    ASSERT f_get_item_num_for_imp_cat('Crown Prosecution Costs', v_context_mac) IS NOT DISTINCT FROM 301,
           'Item Number, context MAC, for Crown Prosecution Costs should be 301';

    ASSERT f_get_item_num_for_imp_cat('Fines', v_context_mac) IS NOT DISTINCT FROM 208,
           'Item Number, context MAC, for Fines should be 208';

    ASSERT f_get_item_num_for_imp_cat('Legal Aid', v_context_mac) IS NOT DISTINCT FROM 209,
           'Item Number, context MAC, for Legal Aid should be 209';

    ASSERT f_get_item_num_for_imp_cat('Victim Surcharge', v_context_mac) IS NOT DISTINCT FROM 405,
           'Item Number, context MAC, for Victim Surcharge should be 405';

    ASSERT f_get_item_num_for_imp_cat('Witness Expenses & Central Fund', v_context_mac) IS NOT DISTINCT FROM 212,
           'Item Number, context MAC, for Witness Expenses & Central Fund should be 212';

    RAISE NOTICE 'TEST 1 PASSED: For all Imposition Categories for context MAC';

END $$;

DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_amount_received t_imp_cat_item_num_context_enum := 'AMOUNT_RECEIVED';
BEGIN
    RAISE NOTICE '=== TEST 2 - Context = AMOUNT_RECEIVED ===';

    ASSERT f_get_item_num_for_imp_cat('Compensation', v_context_amount_received) IS NOT DISTINCT FROM 222,
           'Item Number, context AMOUNT_RECEIVED, for Compensation should be 222';

    ASSERT f_get_item_num_for_imp_cat('Costs', v_context_amount_received) IS NOT DISTINCT FROM 221,
           'Item Number, context AMOUNT_RECEIVED, for Costs should be 221';

    ASSERT f_get_item_num_for_imp_cat('Court Charge', v_context_amount_received) IS NOT DISTINCT FROM 806,
           'Item Number, context AMOUNT_RECEIVED, for Court Charge should be 806';

    ASSERT f_get_item_num_for_imp_cat('Crown Prosecution Costs', v_context_amount_received) IS NOT DISTINCT FROM 302,
           'Item Number, context AMOUNT_RECEIVED, for Crown Prosecution Costs should be 302';

    ASSERT f_get_item_num_for_imp_cat('Fines', v_context_amount_received) IS NOT DISTINCT FROM 216,
           'Item Number, context AMOUNT_RECEIVED, for Fines should be 216';

    ASSERT f_get_item_num_for_imp_cat('Legal Aid', v_context_amount_received) IS NOT DISTINCT FROM 217,
           'Item Number, context AMOUNT_RECEIVED, for Legal Aid should be 217';

    ASSERT f_get_item_num_for_imp_cat('Victim Surcharge', v_context_amount_received) IS NOT DISTINCT FROM 406,
           'Item Number, context AMOUNT_RECEIVED, for Victim Surcharge should be 406';

    ASSERT f_get_item_num_for_imp_cat('Witness Expenses & Central Fund', v_context_amount_received) IS NOT DISTINCT FROM 220,
           'Item Number, context AMOUNT_RECEIVED, for Witness Expenses & Central Fund should be 220';

    RAISE NOTICE 'TEST 2 PASSED: For all Imposition Categories for context AMOUNT_RECEIVED';

END $$;

DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_cash_receipts t_imp_cat_item_num_context_enum := 'CASH_RECEIPTS';
BEGIN
    RAISE NOTICE '=== TEST 3 - Context = CASH_RECEIPTS ===';

    ASSERT f_get_item_num_for_imp_cat('Compensation', v_context_cash_receipts) IS NOT DISTINCT FROM 7,
           'Item Number, context CASH_RECEIPTS, for Compensation should be 7';

    ASSERT f_get_item_num_for_imp_cat('Costs', v_context_cash_receipts) IS NOT DISTINCT FROM 6,
           'Item Number, context CASH_RECEIPTS, for Costs should be 6';

    ASSERT f_get_item_num_for_imp_cat('Court Charge', v_context_cash_receipts) IS NOT DISTINCT FROM 800,
           'Item Number, context CASH_RECEIPTS, for Court Charge should be 800';

    ASSERT f_get_item_num_for_imp_cat('Crown Prosecution Costs', v_context_cash_receipts) IS NOT DISTINCT FROM 40,
           'Item Number, context CASH_RECEIPTS, for Crown Prosecution Costs should be 40';

    ASSERT f_get_item_num_for_imp_cat('Fines', v_context_cash_receipts) IS NOT DISTINCT FROM 1,
           'Item Number, context CASH_RECEIPTS, for Fines should be 1';

    ASSERT f_get_item_num_for_imp_cat('Legal Aid', v_context_cash_receipts) IS NOT DISTINCT FROM 2,
           'Item Number, context CASH_RECEIPTS, for Legal Aid should be 2';

    ASSERT f_get_item_num_for_imp_cat('Victim Surcharge', v_context_cash_receipts) IS NOT DISTINCT FROM 400,
           'Item Number, context CASH_RECEIPTS, for Victim Surcharge should be 400';

    ASSERT f_get_item_num_for_imp_cat('Witness Expenses & Central Fund', v_context_cash_receipts) IS NOT DISTINCT FROM 5,
           'Item Number, context CASH_RECEIPTS, for Witness Expenses & Central Fund should be 5';

    RAISE NOTICE 'TEST 3 PASSED: For all Imposition Categories for context CASH_RECEIPTS';

END $$;

DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_receipts_from_suspense t_imp_cat_item_num_context_enum := 'RECEIPTS_FROM_SUSPENSE';
BEGIN
    RAISE NOTICE '=== TEST 4 - Context = RECEIPTS_FROM_SUSPENSE ===';

    ASSERT f_get_item_num_for_imp_cat('Compensation', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 15,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Compensation should be 15';

    ASSERT f_get_item_num_for_imp_cat('Costs', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 14,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Costs should be 14';

    ASSERT f_get_item_num_for_imp_cat('Court Charge', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 801,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Court Charge should be 801';

    ASSERT f_get_item_num_for_imp_cat('Crown Prosecution Costs', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 41,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Crown Prosecution Costs should be 41';

    ASSERT f_get_item_num_for_imp_cat('Fines', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 9,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Fines should be 9';

    ASSERT f_get_item_num_for_imp_cat('Legal Aid', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 10,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Legal Aid should be 10';

    ASSERT f_get_item_num_for_imp_cat('Victim Surcharge', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 401,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Victim Surcharge should be 401';

    ASSERT f_get_item_num_for_imp_cat('Witness Expenses & Central Fund', v_context_receipts_from_suspense) IS NOT DISTINCT FROM 13,
           'Item Number, context RECEIPTS_FROM_SUSPENSE, for Witness Expenses & Central Fund should be 13';

    RAISE NOTICE 'TEST 4 PASSED: For all Imposition Categories for context RECEIPTS_FROM_SUSPENSE';

END $$;

DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_write_off t_imp_cat_item_num_context_enum := 'WRITE_OFF';
BEGIN
    RAISE NOTICE '=== TEST 5 - Context = WRITE_OFF ===';

    ASSERT f_get_item_num_for_imp_cat('Compensation', v_context_write_off) IS NOT DISTINCT FROM 230,
           'Item Number, context WRITE_OFF, for Compensation should be 230';

    ASSERT f_get_item_num_for_imp_cat('Costs', v_context_write_off) IS NOT DISTINCT FROM 229,
           'Item Number, context WRITE_OFF, for Costs should be 229';

    ASSERT f_get_item_num_for_imp_cat('Court Charge', v_context_write_off) IS NOT DISTINCT FROM 807,
           'Item Number, context WRITE_OFF, for Court Charge should be 807';

    ASSERT f_get_item_num_for_imp_cat('Crown Prosecution Costs', v_context_write_off) IS NOT DISTINCT FROM 303,
           'Item Number, context WRITE_OFF, for Crown Prosecution Costs should be 303';

    ASSERT f_get_item_num_for_imp_cat('Fines', v_context_write_off) IS NOT DISTINCT FROM 224,
           'Item Number, context WRITE_OFF, for Fines should be 224';

    ASSERT f_get_item_num_for_imp_cat('Legal Aid', v_context_write_off) IS NOT DISTINCT FROM 225,
           'Item Number, context WRITE_OFF, for Legal Aid should be 225';

    ASSERT f_get_item_num_for_imp_cat('Victim Surcharge', v_context_write_off) IS NOT DISTINCT FROM 407,
           'Item Number, context WRITE_OFF, for Victim Surcharge should be 407';

    ASSERT f_get_item_num_for_imp_cat('Witness Expenses & Central Fund', v_context_write_off) IS NOT DISTINCT FROM 228,
           'Item Number, context WRITE_OFF, for Witness Expenses & Central Fund should be 228';

    RAISE NOTICE 'TEST 5 PASSED: For all Imposition Categories for context WRITE_OFF';
END $$;

DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== TEST 6 - NULL inputs ===';

    ASSERT f_get_item_num_for_imp_cat(NULL::t_imposition_category_enum, 'MAC') IS NULL,
           'Missing category should return NULL for context MAC';

    ASSERT f_get_item_num_for_imp_cat(NULL::t_imposition_category_enum, 'WRITE_OFF') IS NULL,
           'Missing category should return NULL for context WRITE_OFF';

    ASSERT f_get_item_num_for_imp_cat('Fines', NULL::t_imp_cat_item_num_context_enum) IS NULL,
           'Missing context should return NULL';

    RAISE NOTICE 'TEST 6 PASSED: Missing category or context returns NULL';
END $$;

COMMIT;

-- PostgreSQL requires the enum addition to commit before the value can be used.
ALTER TYPE t_imposition_category_enum ADD VALUE IF NOT EXISTS 'Test_Only';

BEGIN READ ONLY;

DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== TEST 7 - Imposition Category not implemented in the Function ===';

    ASSERT f_get_item_num_for_imp_cat('Test_Only', 'MAC') IS NULL,
           'Unmapped category should return NULL for context MAC';

    ASSERT f_get_item_num_for_imp_cat('Test_Only', 'WRITE_OFF') IS NULL,
           'Unmapped category should return NULL for context WRITE_OFF';

    RAISE NOTICE 'TEST 7 PASSED: Unmapped category returns NULL in MAC and WRITE_OFF';
END $$;

COMMIT;
