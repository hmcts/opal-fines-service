/**
* OPAL Program
*
* MODULE      : p_suspense_court_fees_and_control_totals_unit_test.sql
*
* DESCRIPTION : Unit tests for the stored procedure p_suspense_court_fees_and_control_totals.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ------------------------------------------------------------------------
* 23/11/2026    S Akinkugbe       1.0         PO-10796 Unit tests for p_suspense_court_fees_and_control_totals
*
* 07/12/2026    I Chandio         1.1         PO-10796 QA regression tests for latest matching RP transaction
*
**/


----------------------------------------------------------------------------------------------------------------------
-- Cleanup data before tests
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Cleanup data before tests ===';

   
     DELETE FROM control_totals
     WHERE business_unit_id = 10802;

     DELETE FROM control_totals
     WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801); 
     
     DELETE FROM court_fees_received WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801);

     DELETE FROM court_fees_received WHERE business_unit_id = 10802;
     
     DELETE FROM suspense_transactions WHERE suspense_item_id IN(99348100001,99348100002,99348100003,99348100004,99348100005,99348100006);

     DELETE FROM suspense_transactions WHERE suspense_item_id = 99348100007;
     
     DELETE FROM suspense_items WHERE suspense_item_id IN(99348100001,99348100002,99348100003,99348100004,99348100005,99348100006);

     DELETE FROM suspense_items WHERE suspense_item_id = 99348100007;
     
     DELETE FROM suspense_accounts WHERE suspense_account_id IN(99347100001,99347100002,99347100003,99347100004,99347100005,99347100006);

     DELETE FROM suspense_accounts WHERE suspense_account_id = 99347100007;
     
     DELETE FROM court_fees WHERE court_fee_id IN(99346100001,99346100002,99346100003,99346100004,99346100005,99346100006);

     DELETE FROM court_fees WHERE court_fee_id = 99346100007;
     
     DELETE FROM business_units
     WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801,10802);   

    RAISE NOTICE 'Cleanup completed';
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Test setup
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN


    RAISE NOTICE '=== Setting up test data ===';
    
    INSERT INTO business_units(business_unit_id,business_unit_name,business_unit_code,business_unit_type) 
    VALUES(10796,'PO-10796 Unit Test','U796','Accounting Division'),
          (10797,'PO-10796 Unit Test 2','7961','Accounting Division'),
          (10798,'PO-10796 Unit Test 3','7962','Accounting Division'),
          (10799,'PO-10796 Unit Test 5','7963','Accounting Division'),
          (10800,'PO-10796 Unit Test 6','7964','Accounting Division'),
          (10801,'PO-10796 Unit Test 7','7965','Accounting Division');


	INSERT INTO court_fees(court_fee_id,business_unit_id,court_fee_code,description,amount,stats_code)
	VALUES(99346100001,10796,'TEST10796', 'Test Court Fee 10796',50,'SA10796'),
	      (99346100002,10797,'TEST107961', 'Test Court Fee 107961',150,'SA107961'),
	      (99346100003,10798,'TEST107962', 'Test Court Fee 107962',250,'SA107962'),
	      (99346100004,10799,'TEST107963', 'Test Court Fee 107963',100,'SA107963'),
	      (99346100005,10800,'TEST107964', 'Test Court Fee 107964',100,'SA107964'),
	      (99346100006,10801,'TEST107965', 'Test Court Fee 107964',50,'SA107965');
	
	INSERT INTO suspense_accounts(suspense_account_id,business_unit_id,account_number)
	VALUES(99347100001,10796,'AC244775'),
	      (99347100002,10797,'AC2447751'),
	      (99347100003,10798,'AC2447752'),
	      (99347100004,10799,'AC2447753'),
	      (99347100005,10800,'AC2447754'),
	      (99347100006,10801,'AC2447755');
	
	INSERT INTO suspense_items(suspense_item_id,suspense_account_id,suspense_item_number,suspense_item_type,created_date,payment_method,court_fee_id,version_number)
	VALUES(99348100001,99347100001,1,'CF',CURRENT_TIMESTAMP,'CT',99346100001,1),
	      (99348100002,99347100002,1,'CF',CURRENT_TIMESTAMP,'CT',99346100002,1),
	      (99348100003,99347100003,1,'CF',CURRENT_TIMESTAMP,'CT',99346100003,1), 
	      (99348100004,99347100004,1,'CF',CURRENT_TIMESTAMP,'CT',99346100004,1),
	      (99348100005,99347100005,1,'CF',CURRENT_TIMESTAMP,'CT',99346100005,1),
	      (99348100006,99347100006,1,'CF',CURRENT_TIMESTAMP,'CT',99346100006,1);
	
	
	INSERT INTO suspense_transactions(suspense_transaction_id,suspense_item_id,posted_date,transaction_type,amount,associated_record_type,associated_record_id)
	VALUES(99349100001,99348100001,CURRENT_TIMESTAMP,'CF',250,NULL,NULL),
	      (99349100002,99348100001,CURRENT_TIMESTAMP,'RP',-100,NULL,NULL),
	      (99349100003,99348100002,CURRENT_TIMESTAMP,'CF',250,NULL,NULL),
	      (99349100004,99348100002,CURRENT_TIMESTAMP,'RP',-150,NULL,NULL),
	      (99349100005,99348100003,CURRENT_TIMESTAMP,'CF',500,NULL,NULL),
	      (99349100006,99348100003,CURRENT_TIMESTAMP,'RP',-250,NULL,NULL),
	      (99349100007,99348100004,CURRENT_TIMESTAMP,'CF',250,NULL,NULL),
	      (99349100008,99348100004,CURRENT_TIMESTAMP,'RP',-100,NULL,NULL),
	      (99349100009,99348100005,CURRENT_TIMESTAMP,'CF',250,NULL,NULL),
	      (99349100010,99348100005,CURRENT_TIMESTAMP,'RP',-100,NULL,NULL),
	      (99349100011,99348100006,CURRENT_TIMESTAMP,'CF',250,NULL,NULL),
	      (99349100012,99348100006,CURRENT_TIMESTAMP,'RP',-100,NULL,NULL);
	
	INSERT INTO court_fees_received(court_fee_received_id,business_unit_id,court_fee_id,overpayment,suspense_transaction_id,transferred_date,number_of_items,received_date)
	VALUES(99350100001,10796,99346100001,FALSE,99349100001,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100002,10797,99346100002,FALSE,99349100003,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100003,10798,99346100003,FALSE,99349100005,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100004,10798,99346100003,TRUE,99349100005,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100005,10799,99346100004,FALSE,99349100007,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100006,10800,99346100005,FALSE,99349100009,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100007,10801,99346100006,FALSE,99349100011,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP),
	      (99350100008,10801,99346100006,FALSE,99349100011,CURRENT_TIMESTAMP,1,CURRENT_TIMESTAMP);
	
	 INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
    VALUES (10802, 'PO-10796 QA No CFR', '7966', 'Accounting Division');

    INSERT INTO court_fees (court_fee_id, business_unit_id, court_fee_code, description, amount, stats_code)
    VALUES (99346100007, 10802, 'TEST107966', 'QA Court Fee No CFR', 50, 'SA107966');

    INSERT INTO suspense_accounts (suspense_account_id, business_unit_id, account_number)
    VALUES (99347100007, 10802, 'AC2447756');

    INSERT INTO suspense_items (suspense_item_id, suspense_account_id, suspense_item_number,
                                suspense_item_type, created_date, payment_method, court_fee_id, version_number)
    VALUES (99348100007, 99347100007, 1, 'CF', CURRENT_TIMESTAMP, 'CT', 99346100007, 1);

    INSERT INTO suspense_transactions (suspense_transaction_id, suspense_item_id, posted_date,
                                       transaction_type, amount, associated_record_type, associated_record_id)
    VALUES (99349100013, 99348100007, CURRENT_TIMESTAMP, 'CF', 300, NULL, NULL),
           (99349100014, 99348100007, CURRENT_TIMESTAMP, 'RP', -100, NULL, NULL),
           (99349100015, 99348100007, CURRENT_TIMESTAMP, 'RP', -100, NULL, NULL),
           (99349100016, 99348100007, CURRENT_TIMESTAMP, 'RP', -50, NULL, NULL);

  

    RAISE NOTICE 'Test data setup completed';
END $$;
----------------------------------------------------------------------------------------------------------------------
-- Test 1 Validate input parameters
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
DECLARE
v_error_caught BOOLEAN := FALSE;
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=NULL;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=200;
BEGIN
    RAISE NOTICE '=== Test 1: Reject a NULL Suspense Item ID,Suspense Item Version and Repayment amount ===';

    BEGIN
        CALL p_suspense_court_fees_and_control_totals(
					pi_suspense_item_id :=v_suspense_item_id,
					pi_suspense_item_version :=v_suspense_version_number,
					pi_repayment_amount :=v_repayment_amt);
    EXCEPTION
        WHEN SQLSTATE 'P5001' THEN
            v_error_caught := TRUE;
    END;

    ASSERT v_error_caught, 'Expected SQLSTATE P5001 was not raised';
    ASSERT (SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = 99350100001) = 1,
        'Invalid calls should not change number of items';
        
     
    BEGIN
        v_error_caught:=FALSE;
        v_suspense_item_id:=99348100001;
        v_suspense_version_number:=NULL;
        CALL p_suspense_court_fees_and_control_totals(
					pi_suspense_item_id :=v_suspense_item_id,
					pi_suspense_item_version :=v_suspense_version_number,
					pi_repayment_amount :=v_repayment_amt);
    EXCEPTION
        WHEN SQLSTATE 'P5002' THEN
            v_error_caught := TRUE;
    END;
    
     ASSERT v_error_caught, 'Expected SQLSTATE P5002 was not raised';
     ASSERT (SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = 99350100001) = 1,
        'Invalid calls should not change number of items';
     
     BEGIN
        v_error_caught:=FALSE;
        v_suspense_item_id:=99348100001;
        v_suspense_version_number:=1;
        v_repayment_amt:=NULL;
        CALL p_suspense_court_fees_and_control_totals(
					pi_suspense_item_id :=v_suspense_item_id,
					pi_suspense_item_version :=v_suspense_version_number,
					pi_repayment_amount :=v_repayment_amt);
    EXCEPTION
        WHEN SQLSTATE 'P5003' THEN
            v_error_caught := TRUE;
    END;   
    
     ASSERT v_error_caught, 'Expected SQLSTATE P5003 was not raised';
     ASSERT (SELECT number_of_items FROM court_fees_received WHERE court_fee_received_id = 99350100001) = 1,
        'Invalid calls should not change number of items';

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
-- Test 2 Number of fee to pay greater than 0 and overpaymentb is FALSE
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100001;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=100;
BEGIN
     RAISE NOTICE '=== Test 2: When number of fees to pay is greater than zero ===';
  CALL p_suspense_court_fees_and_control_totals(
pi_suspense_item_id :=v_suspense_item_id,
pi_suspense_item_version :=v_suspense_version_number,
pi_repayment_amount :=v_repayment_amt);

ASSERT (SELECT number_of_items from court_fees_received where suspense_transaction_id=99349100001)=3,'Number of item should be 3';

 RAISE NOTICE 'TEST 2 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 2 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 2 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 3 Number of fee to pay is zero
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100002;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=150;
BEGIN
     RAISE NOTICE '=== Test 3: When number of fees to pay is equal to zero and overpayment is FALSE ===';


ASSERT (SELECT number_of_items from court_fees_received where suspense_transaction_id=99349100003)=1,
'A record is expected for court fee received ID 99350100002';

  CALL p_suspense_court_fees_and_control_totals(
	pi_suspense_item_id :=v_suspense_item_id,
	pi_suspense_item_version :=v_suspense_version_number,
	pi_repayment_amount :=v_repayment_amt);
	
	ASSERT (SELECT 1 from court_fees_received where suspense_transaction_id=99349100003) IS NULL,
'Record for court fee received ID 99350100002 is expected to have been removed ';

 RAISE NOTICE 'TEST 3 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 3 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 3 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 4 Overpayment of fee calculated is zero
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100003;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=250;
BEGIN
     RAISE NOTICE '=== Test 4: When calculated overpayment is equal to zero and court fee received overpayment is TRUE ===';


ASSERT (SELECT number_of_items from court_fees_received where suspense_transaction_id=99349100005 AND overpayment)=1,
'A record is expected for court fee received ID 99350100003';

  CALL p_suspense_court_fees_and_control_totals(
	pi_suspense_item_id :=v_suspense_item_id,
	pi_suspense_item_version :=v_suspense_version_number,
	pi_repayment_amount :=v_repayment_amt);
	
	ASSERT (SELECT 1 from court_fees_received where suspense_transaction_id=99349100005 AND overpayment) IS NULL,
'Record for court fee received ID 99350100003 is expected to have been removed ';

 RAISE NOTICE 'TEST 4 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 4 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 4 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 5 Overpayment of fee calculated is greater than zero and court fee received overpayment is TRUE
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100004;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=100;
BEGIN
     RAISE NOTICE '=== Test 5: When calculated overpayment is equal to zero and court fee received overpayment is TRUE ===';


ASSERT (SELECT COUNT(*) from court_fees_received where business_unit_id=10799)=1,
'Only one record is expected for court fee received business ID 10799';

  CALL p_suspense_court_fees_and_control_totals(
	pi_suspense_item_id :=v_suspense_item_id,
	pi_suspense_item_version :=v_suspense_version_number,
	pi_repayment_amount :=v_repayment_amt);
	
	ASSERT (SELECT COUNT(*) from court_fees_received where business_unit_id=10799)=2,
'Two records are expected for court fee received business ID 10799';

 RAISE NOTICE 'TEST 5 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 5 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 5 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 6 Update control Totals
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100005;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=100;
BEGIN
     RAISE NOTICE '=== Test 6: Check control totals for update ===';


ASSERT (SELECT COUNT(*) from control_totals where business_unit_id=10800 AND item_number=82)=0,
'No record is expected for control totals with business unit ID 10800';

  CALL p_suspense_court_fees_and_control_totals(
	pi_suspense_item_id :=v_suspense_item_id,
	pi_suspense_item_version :=v_suspense_version_number,
	pi_repayment_amount :=v_repayment_amt);
	
	ASSERT (SELECT COUNT(*) from control_totals where business_unit_id=10800 AND item_number=82)=1,
'A records is expected to be created in control totals with business unit ID 10800';

    ASSERT (SELECT COUNT(*) FROM control_totals
            WHERE business_unit_id = 10800
              AND item_number = 82
              AND associated_record_type = 'suspense_transactions'
              AND associated_record_id = '99349100010') = 1,
    'CT item 82 must reference RP transaction 99349100010, not original CF 99349100009';

 RAISE NOTICE 'TEST 6 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 6 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 6 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 7 Check count of deleted  court fees received 
----------------------------------------------------------------------------------------------------------------------
DO 
LANGUAGE 'plpgsql'
$$
DECLARE
v_suspense_item_id suspense_items.suspense_item_id%TYPE:=99348100006;
v_suspense_version_number suspense_items.version_number%TYPE:=1;
v_repayment_amt suspense_transactions.amount%TYPE:=100;
v_error_caught  BOOLEAN:= FALSE;
BEGIN
     RAISE NOTICE '=== Test 7: Throw error when count of court fees received record to be deleted is greater than 1  ===';
 BEGIN
  CALL p_suspense_court_fees_and_control_totals(
pi_suspense_item_id :=v_suspense_item_id,
pi_suspense_item_version :=v_suspense_version_number,
pi_repayment_amount :=v_repayment_amt);
EXCEPTION
  WHEN SQLSTATE 'P5004' THEN
    v_error_caught:= TRUE;
END;

ASSERT v_error_caught,'Error P5004 is expected to be raised';

 RAISE NOTICE 'TEST 7 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 7 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 7 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;                           
END;
$$;

----------------------------------------------------------------------------------------------------------------------
-- Test 8: No court_fees_received record - CT must still reference the latest matching RP
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE plpgsql $$
DECLARE
    v_expected_rp_id suspense_transactions.suspense_transaction_id%TYPE := 99349100015;
BEGIN
    RAISE NOTICE '=== Test 8: No court_fees_received; select latest matching RP ===';

   ASSERT NOT EXISTS (
        SELECT 1 FROM court_fees_received WHERE suspense_transaction_id IN (99349100013, 99349100014, 99349100015, 99349100016)
    ), 'Test fixture must not contain a court_fees_received record';

    CALL p_suspense_court_fees_and_control_totals(
        pi_suspense_item_id      => 99348100007,
        pi_suspense_item_version => 1,
        pi_repayment_amount      => 100
    );

    ASSERT (SELECT COUNT(*) FROM control_totals
            WHERE business_unit_id = 10802
              AND item_number = 82
              AND associated_record_type = 'suspense_transactions'
              AND associated_record_id = v_expected_rp_id::varchar) = 1,
        'CT must link to latest matching RP 99349100015 even without court_fees_received';

    ASSERT (SELECT version_number FROM suspense_items WHERE suspense_item_id = 99348100007) = 2,
        'Suspense item version must increment';

    ASSERT NOT EXISTS (SELECT 1 FROM court_fees_received WHERE business_unit_id = 10802),
        'No court fee received records should be created';

    RAISE NOTICE 'TEST 8 PASSED';
EXCEPTION
    WHEN ASSERT_FAILURE THEN
        RAISE NOTICE 'TEST 8 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        RAISE NOTICE 'TEST 8 FAILED: % - %', SQLSTATE, SQLERRM;
        RAISE;
END $$;

----------------------------------------------------------------------------------------------------------------------
-- Cleanup test data
----------------------------------------------------------------------------------------------------------------------
DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Cleanup test data ===';

    
    DELETE FROM control_totals
     WHERE business_unit_id = 10802;

     DELETE FROM control_totals
     WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801); 
     
     DELETE FROM court_fees_received WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801);

     DELETE FROM court_fees_received WHERE business_unit_id = 10802;
     
     DELETE FROM suspense_transactions WHERE suspense_item_id IN(99348100001,99348100002,99348100003,99348100004,99348100005,99348100006);

     DELETE FROM suspense_transactions WHERE suspense_item_id = 99348100007;
     
     DELETE FROM suspense_items WHERE suspense_item_id IN(99348100001,99348100002,99348100003,99348100004,99348100005,99348100006);

     DELETE FROM suspense_items WHERE suspense_item_id = 99348100007;
     
     DELETE FROM suspense_accounts WHERE suspense_account_id IN(99347100001,99347100002,99347100003,99347100004,99347100005,99347100006);

     DELETE FROM suspense_accounts WHERE suspense_account_id = 99347100007;
     
     DELETE FROM court_fees WHERE court_fee_id IN(99346100001,99346100002,99346100003,99346100004,99346100005,99346100006);

     DELETE FROM court_fees WHERE court_fee_id = 99346100007;
     
     DELETE FROM business_units
     WHERE business_unit_id IN(10796,10797,10798,10799,10800,10801,10802);    
 

    RAISE NOTICE 'Test data cleanup completed';
END $$;



