/**
* OPAL Program
*
* MODULE      : p_adj_def_transactions_control_totals_unit_test.sql
*
* DESCRIPTION : Unit tests for the stored procedure p_adj_def_transactions_control_totals.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ------------------------------------------------------------------------
* 01/12/2026    S Akinkugbe       1.0         PO-11496 Unit tests for p_adj_def_transactions_control_totals
*
**/

----------------------------------------------------------------------------------------------------------------------
-- Cleanup data before tests
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Cleanup data before tests ===';

 DELETE FROM control_totals WHERE business_unit_id IN(10796,10797,10798);
   
DELETE FROM allocations WHERE imposition_id IN(99345100001,99345100002,99345100003);

DELETE FROM impositions WHERE imposition_id IN(99345100001,99345100002,99345100003);

DELETE FROM results WHERE result_id IN('UVEA1','UVEBD1','UEES1');

DELETE FROM creditor_accounts WHERE creditor_account_id IN(99344100001,99344100002,99344100003);

DELETE FROM defendant_transactions WHERE defendant_account_id IN(99342100001,99342100002,99342100003);

DELETE FROM defendant_accounts WHERE defendant_account_id IN(99342100001,99342100002,99342100003);

DELETE FROM courts WHERE court_id IN(99341100001,99341100002,99341100003);

DELETE FROM business_units WHERE business_unit_id IN(10796,10797,10798);


    RAISE NOTICE 'Cleanup completed';
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test setup
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN


    RAISE NOTICE '=== Setting up test data ===';
    
 INSERT INTO business_units(business_unit_id,business_unit_name,business_unit_code,business_unit_type) 
VALUES(10796,'PO-11496 Unit Test','U496','Accounting Division'),
      (10797,'PO-11496 Unit Test2','U497','Accounting Division'),
      (10798,'PO-11496 Unit Test3','U498','Accounting Division');


INSERT INTO courts(court_id,business_unit_id,court_code,name)
VALUES(99341100001,10796,'496','LakesideCC'),
      (99341100002,10797,'497','FenchurchCC'),
      (99341100003,10798,'498','BrentwoodCC');


INSERT INTO defendant_accounts(defendant_account_id,business_unit_id,account_number,imposed_hearing_date,imposing_court_id,amount_imposed,amount_paid,account_balance,account_status,account_type)
VALUES(99342100001,10796,'745677889AK',CURRENT_TIMESTAMP,99341100001,-1500,1500,0,'CS','Fine'),
      (99342100002,10797,'745677890AK',CURRENT_TIMESTAMP,99341100002,-1250,1250,0,'CS','Fine'),
      (99342100003,10798,'745677891AK',CURRENT_TIMESTAMP,99341100003,-1350,1350,0,'CS','Fine');


INSERT INTO defendant_transactions
(defendant_transaction_id, defendant_account_id,posted_date, transaction_type, transaction_amount)
VALUES(99343100001, 99342100001, CURRENT_TIMESTAMP,'PAYMNT'::public."t_defendant_transaction_type_enum", 1500.00),
      (99343100002, 99342100002, CURRENT_TIMESTAMP,'PAYMNT'::public."t_defendant_transaction_type_enum", 1250.00),
      (99343100003, 99342100003, CURRENT_TIMESTAMP,'PAYMNT'::public."t_defendant_transaction_type_enum", 1350.00);

INSERT INTO creditor_accounts
(creditor_account_id, business_unit_id, account_number, creditor_account_type, prosecution_service,repayment,hold_payout,pay_by_bacs)
VALUES(99344100001, 10796, '745677899AK', 'MJ', false,false,false,false),
      (99344100002, 10797, '745677890AK', 'MJ', false,false,false,false),
      (99344100003, 10798, '745677891AK', 'MJ', false,false,false,false);


INSERT INTO results(result_id, result_title, result_title_cy, result_type, active, imposition,imposition_category, imposition_accruing, enforcement, enforcement_override, further_enforcement_warn, further_enforcement_disallow, enforcement_hold, requires_enforcer, generates_hearing, generates_warrant, collection_order, extend_ttp_disallow, extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies, manual_enforcement)
VALUES('UVEA1', 'Collection Order', 'Gorchymyn atafaelu enillion', 'Result', true, true,'Fines', false, TRUE,TRUE,true,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,TRUE,FALSE,false),
      ('UVEBD1', 'Collection Order2', 'Gorchymyn atafaelu enillionttt', 'Result', true, true,'Fines', false, TRUE,TRUE,true,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,TRUE,FALSE,false),
      ('UEES1', 'Collection Order3', 'Gorchymyn atafaelu francottt', 'Result', true, true,NULL, false, TRUE,TRUE,true,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,TRUE,FALSE,false);

INSERT INTO impositions(imposition_id, defendant_account_id, posted_date, result_id, imposed_amount, paid_amount,  creditor_account_id)
VALUES(99345100001, 99342100001, CURRENT_TIMESTAMP,'UVEA1', -1500.00, 1500.00, 99344100001),
      (99345100002, 99342100002, CURRENT_TIMESTAMP,'UVEBD1', -1250.00, 1250.00, 99344100002),
      (99345100003, 99342100003, CURRENT_TIMESTAMP,'UEES1', -1350.00, 1350.00, 99344100003);



INSERT INTO allocations(allocation_id, imposition_id, allocated_date, allocated_amount, transaction_type, allocation_function, defendant_transaction_id)
VALUES(99346100001, 99345100001, CURRENT_TIMESTAMP, 1500.00, 'PAYMNT', '11496Test', 99343100001),
      (99346100002, 99345100002, CURRENT_TIMESTAMP, 1250.00, 'PAYMNT', '11497Test', 99343100002),
      (99346100003, 99345100003, CURRENT_TIMESTAMP, 1350.00, 'PAYMNT', '11498Test', 99343100003);


    RAISE NOTICE 'Test data setup completed';
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test 1 Validate input parameters
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
v_error_caught BOOLEAN := FALSE;
v_defendant_transaction_id defendant_transactions.defendant_transaction_id%TYPE:=NULL;
v_busines_unit_id             business_units.business_unit_id%TYPE:=10796;
BEGIN
    RAISE NOTICE '=== Test 1: Reject a NULL Defendant transaction ID and Business_unit_id ===';

    BEGIN
        CALL p_adj_def_transactions_control_totals(pi_defendant_transaction_id :=v_defendant_transaction_id,
											pi_business_unit_id:=v_busines_unit_id);
    EXCEPTION
        WHEN SQLSTATE 'P5006' THEN
            v_error_caught := TRUE;
    END;

    ASSERT v_error_caught, 'Expected SQLSTATE P5006 was not raised';
    ASSERT (SELECT count(*) from control_totals where business_unit_id=v_busines_unit_id) =0,
        'Invalid calls should not create control totals records';
        
     
    BEGIN
        v_error_caught:=FALSE;
        v_defendant_transaction_id:=99343100001;
        v_busines_unit_id:=NULL;
        CALL p_adj_def_transactions_control_totals(pi_defendant_transaction_id :=v_defendant_transaction_id,
											pi_business_unit_id:=v_busines_unit_id);
    EXCEPTION
        WHEN SQLSTATE 'P5007' THEN
            v_error_caught := TRUE;
    END;
    
     ASSERT v_error_caught, 'Expected SQLSTATE P5007 was not raised';
      ASSERT (SELECT count(*) from control_totals where business_unit_id=v_busines_unit_id) =0,
       'Invalid calls should not create control totals records';
     
    
    RAISE NOTICE 'TEST 1 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 1 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 1 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test 2 Create Control Totals Record for Fines Imposition Category
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
v_error_caught BOOLEAN := FALSE;
v_defendant_transaction_id defendant_transactions.defendant_transaction_id%TYPE:=99343100002;
v_busines_unit_id             business_units.business_unit_id%TYPE:=10797;
BEGIN
    RAISE NOTICE '=== Test 2: Ensure 2 Control Totals records are created for imposition category Fines ===';

   
        CALL p_adj_def_transactions_control_totals(pi_defendant_transaction_id :=v_defendant_transaction_id,
											pi_business_unit_id:=v_busines_unit_id);
   

    ASSERT (SELECT COUNT(*) FROM control_totals WHERE business_unit_id=v_busines_unit_id AND item_number=216 AND associated_record_type='allocations')=1, 'AMOUNT_RECEIVED related record is expected to be created';
    ASSERT (SELECT count(*) from control_totals where business_unit_id=v_busines_unit_id AND item_number=1 AND associated_record_type='allocations') =1,
        'CASH_RECEIPTS related record is expected to be created';
             
    
    RAISE NOTICE 'TEST 2 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 2 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 2 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END $$;
----------------------------------------------------------------------------------------------------------------------
-- Test 3 Check null imposition category
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
v_error_caught BOOLEAN := FALSE;
v_defendant_transaction_id defendant_transactions.defendant_transaction_id%TYPE:=99343100003;
v_busines_unit_id             business_units.business_unit_id%TYPE:=10798;
BEGIN
    RAISE NOTICE '=== Test 3: Reject a NULL Result Imposition Category ===';

    BEGIN
        CALL p_adj_def_transactions_control_totals(pi_defendant_transaction_id :=v_defendant_transaction_id,
											pi_business_unit_id:=v_busines_unit_id);
    EXCEPTION
        WHEN SQLSTATE 'P5008' THEN
            v_error_caught := TRUE;
    END;

    ASSERT v_error_caught, 'Expected SQLSTATE P5008 was not raised';
    ASSERT (SELECT count(*) from control_totals where business_unit_id=v_busines_unit_id) =0,
        'Invalid calls should not create control totals records';
             
    
    RAISE NOTICE 'TEST 3 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 3 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 3 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END $$;


----------------------------------------------------------------------------------------------------------------------
-- Cleanup test data
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Cleanup test data ===';

DELETE FROM control_totals WHERE business_unit_id IN(10796,10797,10798);
   
DELETE FROM allocations WHERE imposition_id IN(99345100001,99345100002,99345100003);

DELETE FROM impositions WHERE imposition_id IN(99345100001,99345100002,99345100003);

DELETE FROM results WHERE result_id IN('UVEA1','UVEBD1','UEES1');

DELETE FROM creditor_accounts WHERE creditor_account_id IN(99344100001,99344100002,99344100003);

DELETE FROM defendant_transactions WHERE defendant_account_id IN(99342100001,99342100002,99342100003);

DELETE FROM defendant_accounts WHERE defendant_account_id IN(99342100001,99342100002,99342100003);

DELETE FROM courts WHERE court_id IN(99341100001,99341100002,99341100003);

DELETE FROM business_units WHERE business_unit_id IN(10796,10797,10798);


 

    RAISE NOTICE 'Test data cleanup completed';
END $$;
