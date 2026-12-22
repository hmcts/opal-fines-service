/**
* OPAL Program
*
* MODULE      : p_insert_payment_in_unit_tests.sql
*
* DESCRIPTION : Unit tests for the stored procedure p_insert_payment_in.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ------------------------------------------------------------------------
* 11/12/2026    C Cho       1.0         PO-11600 Unit tests for p_insert_payment_in
*
**/
\timing

DO $$
BEGIN
    RAISE NOTICE '=== Setting up test data ===';

    INSERT INTO business_units (
        business_unit_id,
        business_unit_name,
        business_unit_code,
        business_unit_type
    ) VALUES (
        11600,
        'Payment In Unit Test',
        'U600',
        'Accounting Division'
    );

    INSERT INTO tills (
        till_id,
        business_unit_id,
        till_number,
        owned_by
    ) VALUES (
        999900011600,
        11600,
        1,
        'P11600UT'
    );

    RAISE NOTICE 'Test data setup completed';
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test 1: Insert a payment with the default flags
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
    v_payment payments_in%ROWTYPE;
BEGIN
    RAISE NOTICE '=== TEST 1: Insert a payment with the default flags ===';

    CALL p_insert_payment_in(
        pi_till_id := 999900011600::BIGINT,
        pi_payment_amount := 12.34::NUMERIC,
        pi_payment_method := 'CT'::t_payment_method_enum,
        pi_destination_type := 'F'::t_pi_destination_type_enum
    );

    SELECT *
      INTO v_payment
      FROM payments_in
     WHERE till_id = 999900011600;

    ASSERT v_payment.payment_in_id IS NOT NULL, 'A payment should have been inserted';
    ASSERT v_payment.payment_amount = 12.34, 'payment_amount should match';
    ASSERT v_payment.payment_method = 'CT', 'payment_method should match';
    ASSERT v_payment.destination_type = 'F', 'destination_type should match';
    ASSERT v_payment.allocated IS FALSE, 'allocated should be FALSE';
    ASSERT v_payment.receipt IS FALSE, 'receipt should default to FALSE';
    ASSERT v_payment.auto_payment IS FALSE, 'auto_payment should default to FALSE';

    RAISE NOTICE 'TEST 1 PASSED';
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test 2: Reject a payment for a till that does not exist
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
    k_missing_till_id CONSTANT tills.till_id%TYPE := 999900011601;
    v_constraint_name          TEXT;
    v_error_caught             BOOLEAN := FALSE;
BEGIN
    RAISE NOTICE '=== TEST 2: Reject a payment for a till that does not exist ===';

    BEGIN
        CALL p_insert_payment_in(
            pi_till_id := k_missing_till_id,
            pi_payment_amount := 12.34::NUMERIC,
            pi_payment_method := 'CT'::t_payment_method_enum,
            pi_destination_type := 'F'::t_pi_destination_type_enum
        );
    EXCEPTION
        WHEN SQLSTATE '23503' THEN
            GET STACKED DIAGNOSTICS v_constraint_name = CONSTRAINT_NAME;

            ASSERT v_constraint_name = 'pi_till_id_fk', 'The error should preserve the payment till constraint name';
            v_error_caught := TRUE;
    END;

    ASSERT v_error_caught, 'A 23503 error should have been raised for a missing till';
    ASSERT NOT EXISTS (SELECT 1 FROM payments_in WHERE till_id = k_missing_till_id),
        'A failed call must leave no payment for the missing till';

    RAISE NOTICE 'TEST 2 PASSED';
END $$;

ROLLBACK;
