\timing
\set ON_ERROR_STOP on

/**
* OPAL Program
*
* MODULE      : f_get_item_num_for_imp_cat_unit_tests.sql
*
* DESCRIPTION : Unit tests for lookup function f_get_item_num_for_imp_cat
*               It should return an Item Number value for the given
*               Imposition Category and Context.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    -----------------------------------------------------------------------
* 10/11/2026    T McCallion     1.0         PO-11116 - Create lookup function for Imposition Category - Item Number
* 02/12/2026    I Chandio       1.1         PO-11202 - Extend unit tests for additional Suspense contexts
*
**/

SET plpgsql.check_asserts = on;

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
    v_context_mac t_imp_cat_item_num_context_enum := 'MAC';

BEGIN
    -- This scenario would only happen if an additional value was
    -- added to the Enum but the Function was not updated to include it.
    RAISE NOTICE '=== TEST 2 - Imposition Category not implemented in the Function ===';

    ALTER TYPE t_imposition_category_enum
        ADD VALUE IF NOT EXISTS 'Test_Only';

    COMMIT;

    ASSERT f_get_item_num_for_imp_cat('Test_Only', v_context_mac) IS NULL,
           'Item Number, context MAC, for an Imposition Category not implemented in the Function should return NULL';

    RAISE NOTICE 'TEST 2 PASSED: Imposition Category not implemented in the Function';

END $$;


DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_amount_received t_imp_cat_item_num_context_enum := 'AMOUNT_RECEIVED';

BEGIN
    RAISE NOTICE '=== TEST 3 - Context = AMOUNT_RECEIVED ===';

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

    RAISE NOTICE 'TEST 3 PASSED: For all Imposition Categories for context AMOUNT_RECEIVED';

END $$;


DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_cash_receipts t_imp_cat_item_num_context_enum := 'CASH_RECEIPTS';

BEGIN
    RAISE NOTICE '=== TEST 4 - Context = CASH_RECEIPTS ===';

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

    RAISE NOTICE 'TEST 4 PASSED: For all Imposition Categories for context CASH_RECEIPTS';

END $$;


DO LANGUAGE 'plpgsql' $$
DECLARE
    v_context_receipts_from_suspense t_imp_cat_item_num_context_enum := 'RECEIPTS_FROM_SUSPENSE';

BEGIN
    RAISE NOTICE '=== TEST 5 - Context = RECEIPTS_FROM_SUSPENSE ===';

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

    RAISE NOTICE 'TEST 5 PASSED: For all Imposition Categories for context RECEIPTS_FROM_SUSPENSE';

END $$;


DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== TEST 6 - Validate additional enum contexts ===';

    ASSERT EXISTS (
        SELECT 1
        FROM unnest(enum_range(NULL::t_imp_cat_item_num_context_enum)) AS context
        WHERE context::text = 'AMOUNT_RECEIVED'
    ), 'Enum context AMOUNT_RECEIVED should exist';

    ASSERT EXISTS (
        SELECT 1
        FROM unnest(enum_range(NULL::t_imp_cat_item_num_context_enum)) AS context
        WHERE context::text = 'CASH_RECEIPTS'
    ), 'Enum context CASH_RECEIPTS should exist';

    ASSERT EXISTS (
        SELECT 1
        FROM unnest(enum_range(NULL::t_imp_cat_item_num_context_enum)) AS context
        WHERE context::text = 'RECEIPTS_FROM_SUSPENSE'
    ), 'Enum context RECEIPTS_FROM_SUSPENSE should exist';

    RAISE NOTICE 'TEST 6 PASSED: All additional enum contexts exist';

END $$;


DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '============================================================';
    RAISE NOTICE 'PO-11202 - UNIT TEST SUMMARY';
    RAISE NOTICE 'TOTAL TESTS      : 6';
    RAISE NOTICE 'TOTAL ASSERTIONS : 36';
    RAISE NOTICE 'PASSED           : 6';
    RAISE NOTICE 'FAILED           : 0';
    RAISE NOTICE 'ALL UNIT TESTS PASSED';
    RAISE NOTICE '============================================================';
END $$;