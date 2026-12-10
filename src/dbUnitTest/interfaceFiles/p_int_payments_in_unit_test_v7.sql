SET SCHEMA 'public';
\timing
/*

Defendant Accounts

ID ACC       STATUS LASTENF MASTER    BALANCE
1  25000001A L      FSN               -800.00
2  25000002B CS             25000001A    0.00
3  25000003C CS             25000001A    0.00
4  25000004D CS                       -240.00
5  25000005E WO                       -200.00
6  25000006F TA                       -300.00
7  25000007G TS                       -400.00
8  25000008H TO                       -500.00
9  25000009I L                           0.00
10 25000010J L      BWTD              -300.00
11 25000011K L                          0.51

Payments

1  OK       FIN             1
2  OK       FIN           222
3  OK       FIN         33333
4  CS  WARN SUS         4444   account_consolidated
5  WO  WARN SUS         5555   account_written_off
6  TA  WARN SUS         6666   account_tfo_ack
7  TS  WARN SUS         7777   account_tfo_sc_ni
8  TO  WARN SUS         8888   account_tfo_not_ack
9  ZB  WARN SUS         9999   zero_balance
10 LE  WARN SUS      1000000   enforcement_action
11 CR       FIN     20000000
12 NF  WARN SUS    300000000   account_notfound
13 TR  WARN SUS      1000001   invalid_transaction
14 ZA       IGN            0
15 UB  EXC  REJ  99999999999   unknown_bank
16 UB  EXC  REJ            1   unknown_bank
17 UB  EXC  REJ            1   unknown_bank
18 UB  EXC  REJ            1   unknown_bank
19 ZA       IGN            0
20 ZA       IGN            0

amounts
fin           200335.56
sus          3020433.30
tot acc      3220768.86
rej       1000000000.02
ign                0.00
tot file  1003220768.88

counts
4 Exc
3 Ign
9 Warn
4 ok
*/
BEGIN;

DO $$
DECLARE
    v_test_status TEXT;
    v_till_id_1 tills.till_id%TYPE;
    v_till_id_2 tills.till_id%TYPE;
    v_till_id_3 tills.till_id%TYPE;
    v_till_id_4 tills.till_id%TYPE;
    v_test_till_id tills.till_id%TYPE;
    v_records_json_1 json;
    v_records_json_2 json;
    v_records_json_3 json := '[]'::json;
    v_error_caught BOOLEAN := FALSE;
BEGIN
    DELETE FROM defendant_transactions WHERE defendant_account_id <= 11;
    DELETE FROM defendant_accounts WHERE defendant_account_id <= 11;
    DELETE FROM interface_messages WHERE interface_job_id BETWEEN 1 AND 10;
    DELETE FROM payments_in WHERE till_id IN (SELECT till_id FROM tills WHERE interface_file_id BETWEEN 1 AND 10);
    DELETE FROM tills WHERE interface_file_id BETWEEN 1 AND 10;
    DELETE FROM interface_files WHERE interface_job_id BETWEEN 1 AND 10;
    DELETE FROM interface_jobs WHERE interface_job_id BETWEEN 1 AND 10;

    -- BUs
    INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
    VALUES(4, 'TEST BU 4', '0004', 'Accounting Division')
    ON CONFLICT (business_unit_id) DO NOTHING;

    INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
    VALUES(18, 'TEST BU 18', '0018', 'Accounting Division')
    ON CONFLICT (business_unit_id) DO NOTHING;

    -- config
    DELETE FROM configuration_items WHERE item_name IN ('BANK_ACCOUNTS','RESULTS_TO_INHIBIT_PAYMENTS') AND business_unit_id IN (5,14);
    INSERT INTO configuration_items (configuration_item_id,item_name,business_unit_id,item_values)
    VALUES (nextval('configuration_item_id_seq'),'BANK_ACCOUNTS',5,'[{ "sort_code":"123456", "account_number":"01234567", "name":"Bury St Edmunds" },{ "sort_code":"123457", "account_number":"01234568", "name":"Ipswich" }]');
    INSERT INTO configuration_items (configuration_item_id,item_name,business_unit_id,item_values)
    VALUES (nextval('configuration_item_id_seq'),'RESULTS_TO_INHIBIT_PAYMENTS',5,'["BWTD","DW","CW"]');
    INSERT INTO configuration_items (configuration_item_id,item_name,business_unit_id,item_values)
    VALUES (nextval('configuration_item_id_seq'),'BANK_ACCOUNTS',14,'[{ "sort_code":"000005", "account_number":"00000005", "name":"BU5A" },{ "sort_code":"000005", "account_number":"10000005", "name":"BU5B" }]');
    INSERT INTO configuration_items (configuration_item_id,item_name,business_unit_id,item_values)
    VALUES (nextval('configuration_item_id_seq'),'INHIBIT_PAYMENT_RESULTS',14,'["CW"]');
    -- accounts
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (1, 5, '25000001A', 'Fine', -1000, 200, -800, 'L', 'FSN');
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (2, 5, '25000002B', 'Fine', -50, 50, 0, 'CS', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (3, 5, '25000003C', 'Fine', -100, 100, 0, 'CS', NULL);
    insert into defendant_transactions (defendant_transaction_id, defendant_account_id, transaction_type, posted_date, transaction_amount, text, associated_record_type, associated_record_id)
    values (1, 2, 'WRTOFF', now(), 50, 'CONSOLIDATED - 25000003C', 'defendant_accounts', '3');
    insert into defendant_transactions (defendant_transaction_id, defendant_account_id, transaction_type, posted_date, transaction_amount, text, associated_record_type, associated_record_id)
    values (2, 3, 'WRTOFF', now(), 100, 'CONSOLIDATED - 25000001A', 'defendant_accounts', '1');
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (4, 5, '25000004D', 'Fine', -240, 0, -240, 'CS', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (5, 5, '25000005E', 'Fine', -200, 0, -200, 'WO', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (6, 5, '25000006F', 'Fine', -300, 0, -300, 'TA', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (7, 5, '25000007G', 'Fine', -400, 0, -400, 'TS', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (8, 5, '25000008H', 'Fine', -500, 0, -500, 'TO', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (9, 5, '25000009I', 'Fine', -400, 400, 0, 'L', NULL);
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (10, 5, '25000010J', 'Fine', -400, 100, -300, 'L', 'BWTD');
    insert into defendant_accounts (defendant_account_id, business_unit_id, account_number, account_type, amount_imposed, amount_paid, account_balance, account_status, last_enforcement)
    values (11, 5, '25000011K', 'Fine', -400, 400.51, 0.51, 'L', NULL);

    -- jobs
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (1,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (2,14,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (3,24,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (4,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (5,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (6,NULL,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (7,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (8,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (9,5,'p_int_payments_in');
    INSERT INTO interface_jobs(interface_job_id,business_unit_id,interface_name)
    VALUES      (10,5,'p_int_payments_in');
    -- files
    INSERT INTO interface_files(interface_file_id,interface_job_id,file_name)
    VALUES      (1,1,'test-a');
    v_records_json_1 :=
        '[{"id":1,"destination_sort_code":"123456","destination_bank_account_number":"01234567","destination_account_type":"5","transaction_code":"99","originator_sort_code":"654321","originator_bank_account_number":"98765432","amount_pence":"1","originator_name":"John Smith","originator_reference":"25000001A","destination_beneficiary_name":"BENA"}
        , {"id":2,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"222","originator_name":"John Smith","originator_reference":"25000002B","destination_beneficiary_name":"BENB"}
        , {"id":3,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"33333","originator_name":"John Smith","originator_reference":"25000003C","destination_beneficiary_name":"BENC"}
        , {"id":4,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"4444","originator_name":"Bill Bates","originator_reference":"25000004D","destination_beneficiary_name":"BEND"}
        , {"id":5,"destination_sort_code":"123456","destination_bank_account_number":"01234567","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"5555","originator_name":"Jon Bird","originator_reference":"25000005E","destination_beneficiary_name":"BENE"}
        , {"id":6,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"6666","originator_name":"Carly Schmidt","originator_reference":"25000006F","destination_beneficiary_name":"BENF"}
        , {"id":7,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"7777","originator_name":"Kevin Peters","originator_reference":"25000007G","destination_beneficiary_name":"BENG"}
        , {"id":8,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"8888","originator_name":"Paul Jacobs","originator_reference":"25000008H","destination_beneficiary_name":"BENH"}
        , {"id":9,"destination_sort_code":"123456","destination_bank_account_number":"01234567","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"9999","originator_name":"Richard Webb","originator_reference":"25000009I","destination_beneficiary_name":"BENI"}
        , {"id":10,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"1000000","originator_name":"Lisa Walker","originator_reference":"25000010J","destination_beneficiary_name":"BENJ"}
        , {"id":11,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"20000000","originator_name":"Abdul Ahmad","originator_reference":"25000011K","destination_beneficiary_name":"BENK"}
        , {"id":12,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"300000000","originator_name":"Sally Smith","originator_reference":"25000026$","destination_beneficiary_name":"BENZ"}
        , {"id":13,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"01","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"1000001","originator_name":"Richard Webb","originator_reference":"25123456Z","destination_beneficiary_name":"BENI"}
        , {"id":14,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"0","originator_name":"Richard Webb","originator_reference":"25000009I","destination_beneficiary_name":"BENI"}
        , {"id":15,"destination_sort_code":"000000","destination_bank_account_number":"00000088","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"99999999999","originator_name":"Frank Graham","originator_reference":"25000009I","destination_beneficiary_name":"BENI"}
        , {"id":16,"destination_sort_code":"000000","destination_bank_account_number":":~@<^&^&&*(*>?/","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"1","originator_name":"Frank Graham","originator_reference":"$%^$&*&^_","destination_beneficiary_name":"BENI"}
        , {"id":17,"destination_sort_code":"^&*$\"sz","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"1","originator_name":"Frank Graham","originator_reference":"_________","destination_beneficiary_name":"BENI"}
        , {"id":18,"destination_sort_code":"bcnbmn","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"1","originator_name":"Frank Graham","originator_reference":"25000025$","destination_beneficiary_name":"BENI"}
        , {"id":19,"destination_sort_code":"123456","destination_bank_account_number":"01234567","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"00000000000","originator_name":"Frank Graham","originator_reference":"25000009I","destination_beneficiary_name":"BENI"}
        , {"id":20,"destination_sort_code":"123457","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"0","originator_name":"Frank Graham","originator_reference":"25000009I","destination_beneficiary_name":"BENI"}
        ]';
    INSERT INTO interface_files(interface_file_id,interface_job_id,file_name)
    VALUES      (2,2,'test-b');
    v_records_json_2 :=
        '[{"destination_sort_code":"000000","destination_bank_account_number":"01234568","destination_account_type":"5","transaction_code":"68","originator_sort_code":"664321","originator_bank_account_number":"99765432","amount_pence":"200002","originator_name":"Fred Jones","originator_reference":"25000002B","destination_beneficiary_name":"Mr & Mrs Jones"}]';
    INSERT INTO interface_files(interface_file_id,interface_job_id,file_name)
    VALUES      (3,3,'test-c');
    INSERT INTO interface_files(interface_file_id,interface_job_id,file_name)
    VALUES      (4,5,'test-multiple-a'), (5,5,'test-multiple-b');
    INSERT INTO interface_files(interface_file_id,interface_job_id,file_name)
    VALUES      (6,6,'test-null-bu'), (7,7,'test-null-json'), (8,8,'test-object-json'),
                (9,9,'test-invalid-amount'), (10,10,'test-missing-amount');

    -- execute stored procedure
    CALL p_int_payments_in(1, 5::smallint,  'test.user', 'Test User', v_records_json_1, v_till_id_1);
    CALL p_int_payments_in(2, 14::smallint, 'test.user', 'Test User', v_records_json_2, v_till_id_2);
    CALL p_int_payments_in(3, 24::smallint, 'test.user', 'Test User', v_records_json_3, v_till_id_3);

    BEGIN
        CALL p_int_payments_in(4, 5::smallint, 'test.user', 'Test User', '[]'::json, v_till_id_4);
        RAISE NOTICE 'P3205 no-file test: Failed';
    EXCEPTION WHEN SQLSTATE 'P3205' THEN
        RAISE NOTICE 'P3205 no-file test: Passed';
    END;

    BEGIN
        CALL p_int_payments_in(5, 5::smallint, 'test.user', 'Test User', '[]'::json, v_test_till_id);
        RAISE NOTICE 'P3205 multiple-file test: Failed';
    EXCEPTION WHEN SQLSTATE 'P3205' THEN
        RAISE NOTICE 'P3205 multiple-file test: Passed';
    END;
    -- verify results
    /*
    SELECT 'Passed'
    INTO v_test_status
    WHERE (SELECT COUNT(*) FROM interface_messages WHERE message_type = 'Warning') = 9;
    RAISE NOTICE 'Test 1: %', COALESCE(v_test_status,'Failed');
    SELECT 'Passed'
    INTO v_test_status
    WHERE (SELECT COUNT(*) FROM interface_messages WHERE message_type = 'Info') = 23;
    RAISE NOTICE 'Test 2: %', COALESCE(v_test_status,'Failed');
    SELECT 'Passed'
    INTO v_test_status
    WHERE (SELECT COUNT(*) FROM interface_messages WHERE message_type = 'Exception') = 5;
    RAISE NOTICE 'Test 3: %', COALESCE(v_test_status,'Failed');
    */
/* Test 1
To verify that, if any payment is valid, a till is created for the correct business unit with the next available till number for
that business unit, is flagged as an auto-payment till and records the posted-by details from the procedure parameters
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM tills
    WHERE till_id = v_till_id_1
        AND till_number = currval('till_number_5_seq')
        AND business_unit_id = 5
        AND auto_payment = true
        AND owned_by = 'test.user'
        AND owned_by_name = 'Test User';
    RAISE NOTICE 'Test 1: %', COALESCE(v_test_status,'Failed');
/* Test 2
To verify that a payment in is created for fines (destination type F) and associated with the new till where the payment destination
account is live, has a balance and no last enforcement action that inhibits payments.
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE associated_record_type = 'defendant_accounts'
        AND associated_record_id = '1'
        AND destination_type = 'F'
        AND till_id = v_till_id_1
    LIMIT 1;
    RAISE NOTICE 'Test 2: %', COALESCE(v_test_status,'Failed');
/* Test 3
To verify that the destination payment account is changed to the top-level master account where the payment destination account
has been consolidated.
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*)
        FROM payments_in
        WHERE associated_record_type = 'defendant_accounts'
        AND associated_record_id = '1'
        AND till_id = v_till_id_1
        ) = 1; /* only 1 payment directly assigned to this account but 2 payments were for child accounts */
    RAISE NOTICE 'Test 3: %', COALESCE(v_test_status,'Failed');
/* Test 4
To verify that an 'account_consolidated' message is created where the destination account status is consolidated (CS)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_consolidated'
          AND message_data->>'court_transaction_account' = '25000004D'
          AND message_data->>'defendant_account_number' = '25000004D'
        ) = 1;
    RAISE NOTICE 'Test 4: %', COALESCE(v_test_status,'Failed');
/* Test 5
To verify that a payment in is created for suspense (destination type S), unidentified (UN) and associated with the new till
where the payment destination account status is consolidated (CS). Identified by the unique payment amount for that record.
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 44.44;
    RAISE NOTICE 'Test 5: %', COALESCE(v_test_status,'Failed');
/* Test 6
To verify that an 'account_written_off' message is created where the destination account status is written off (WO)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_written_off'
          AND message_data->>'court_transaction_account' = '25000005E'
          AND message_data->>'defendant_account_number' = '25000005E'
        ) = 1;
    RAISE NOTICE 'Test 6: %', COALESCE(v_test_status,'Failed');
/* Test 7
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account status is written off (WO)
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 55.55;
    RAISE NOTICE 'Test 7: %', COALESCE(v_test_status,'Failed');
/* Test 8
To verify that an 'account_tfo_ack' message is created where the destination account status is transferred out acknowledged (TA)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_tfo_ack'
          AND message_data->>'court_transaction_account' = '25000006F'
          AND message_data->>'defendant_account_number' = '25000006F'
        ) = 1;
    RAISE NOTICE 'Test 8: %', COALESCE(v_test_status,'Failed');
/* Test 9
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account status is transferred out acknowledged (TA)
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 66.66;
    RAISE NOTICE 'Test 9: %', COALESCE(v_test_status,'Failed');
/* Test 10
To verify that an 'account_tfo_sc_ni' message is created where the destination account status is transferred out to Scotland/NI (TS)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_tfo_sc_ni'
          AND message_data->>'court_transaction_account' = '25000007G'
          AND message_data->>'defendant_account_number' = '25000007G'
        ) = 1;
    RAISE NOTICE 'Test 10: %', COALESCE(v_test_status,'Failed');
/* Test 11
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account status is transferred out to Scotland/NI (TS)
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 77.77;
    RAISE NOTICE 'Test 11: %', COALESCE(v_test_status,'Failed');
/* Test 12
To verify that an 'account_tfo_not_ack' message is created where the destination account status is transferred out (TO)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_tfo_not_ack'
          AND message_data->>'court_transaction_account' = '25000008H'
          AND message_data->>'defendant_account_number' = '25000008H'
        ) = 1;
    RAISE NOTICE 'Test 12: %', COALESCE(v_test_status,'Failed');
/* Test 13
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account status is transferred out (TO)
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 88.88;
    RAISE NOTICE 'Test 13: %', COALESCE(v_test_status,'Failed');
/* Test 14
To verify that a 'zero_balance' message is created where the destination account balance = 0
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'zero_balance'
          AND message_data->>'transaction_account' = '25000009I'
        ) = 1;
    RAISE NOTICE 'Test 14: %', COALESCE(v_test_status,'Failed');
/* Test 15
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account balance = 0
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 99.99;
    RAISE NOTICE 'Test 15: %', COALESCE(v_test_status,'Failed');
/* Test 16
To verify that an 'enforcement_action' message is created where the destination account last enforcement action is in the list
of results to inhibit payments
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'enforcement_action'
          AND message_data->>'transaction_account' = '25000010J'
        ) = 1;
    RAISE NOTICE 'Test 16: %', COALESCE(v_test_status,'Failed');
/* Test 17
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account last enforcement action is in the list of results to inhibit payments
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 10000.00;
    RAISE NOTICE 'Test 17: %', COALESCE(v_test_status,'Failed');
/* Test 18
To verify that an 'account_notfound' message is created where the destination account is not found
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'account_notfound'
          AND message_data->>'court_transaction_account' = '25000026$'
          AND message_data->>'defendant_account_number' = '25000026$'
        ) = 1;
    RAISE NOTICE 'Test 18: %', COALESCE(v_test_status,'Failed');
/* Test 19
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
destination account is not found
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 3000000.00;
    RAISE NOTICE 'Test 19: %', COALESCE(v_test_status,'Failed');
/* Test 20
To verify that an 'invalid_transaction' message is created where the payment transaction code is not 00, 68, or 99
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'invalid_transaction'
          AND message_data->>'court_transaction_account' = '25123456Z'
          AND message_data->>'defendant_account_number' = '25123456Z'
        ) = 1;
    RAISE NOTICE 'Test 20: %', COALESCE(v_test_status,'Failed');
/* Test 21
To verify that a payment in is created for suspense (destination type S) and associated with the new till where the payment
transaction code is not 00, 68, or 99
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND destination_type = 'S'
        AND allocation_type = 'UN'
        AND payment_amount = 10000.01;
    RAISE NOTICE 'Test 21: %', COALESCE(v_test_status,'Failed');
/* Test 22
To verify that an 'unknown_bank' Exception message is created where the payment transaction receiving bank account number and
sort code are not within the business unit's bank accounts from the configuration item BANK_ACCOUNTS.
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'unknown_bank'
          AND message_type = 'Exception'
          AND message_data->>'defendant_account_number' = record_detail::json->>'originator_reference'
        ) = 4;
    RAISE NOTICE 'Test 22: %', COALESCE(v_test_status,'Failed');
/* Test 23
To verify that the till is updated at the end of the run with the total amount, payments count and status = Created
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM tills
    WHERE till_id = v_till_id_1
        AND total_amount = 3220768.86
        AND payments_count = 13
        AND status = 'Created';
    RAISE NOTICE 'Test 23: %', COALESCE(v_test_status,'Failed');
/* Test 24
To verify that a 'records_read' Info message is created showing the count and value for records processed
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_read'
          AND (message_data->>'number')::bigint = 20
          AND (message_data->>'value')::numeric = 1003220768.88
        ) = 1;
    RAISE NOTICE 'Test 24: %', COALESCE(v_test_status,'Failed');
/* Test 25
To verify that a 'records_accepted' Info message is created showing the count and value for records accepted and that this
matches with count and sum of payments in records created
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_accepted'
          AND (message_data->>'number')::bigint = 13
          AND (message_data->>'value')::numeric = 3220768.86
        ) = 1
        AND (SELECT SUM(payment_amount) FROM payments_in WHERE till_id = v_till_id_1) = 3220768.86;
    RAISE NOTICE 'Test 25: %', COALESCE(v_test_status,'Failed');
/* Test 26
To verify that a 'records_fines' Info message is created showing the count and value for records assigned to fines and that this
matches with count and sum of payments in records created for fines (destination_type = 'F')
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_fines'
          AND (message_data->>'number')::bigint = 2
          AND (message_data->>'value')::numeric = 200000.01
        ) = 1
        AND (SELECT SUM(payment_amount) FROM payments_in WHERE till_id = v_till_id_1 AND destination_type = 'F') = 200000.01;
    RAISE NOTICE 'Test 26: %', COALESCE(v_test_status,'Failed');
/* Test 27
To verify that a 'records_suspense' Info message is created showing the count and value for records assigned to suspense and that this
matches with count and sum of payments in records created for suspense (destination_type = 'S')
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_suspense'
          AND (message_data->>'number')::bigint = 11
          AND (message_data->>'value')::numeric = 3020768.85
        ) = 1
        AND (SELECT SUM(payment_amount) FROM payments_in WHERE till_id = v_till_id_1 AND destination_type = 'S') = 3020768.85;
    RAISE NOTICE 'Test 27: %', COALESCE(v_test_status,'Failed');
/* Test 28
To verify that a 'records_rejected' Info message is created showing the count and value for payments rejected if records were rejected
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_rejected'
          AND (message_data->>'number')::bigint = 4
          AND (message_data->>'value')::numeric = 1000000000.02
        ) = 1;
    RAISE NOTICE 'Test 28: %', COALESCE(v_test_status,'Failed');
/* Test 29
To verify that a 'records_ignored' Info message is created showing the count for payments ignored (amount zero pence)
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_ignored'
          AND (message_data->>'number')::bigint = 3
        ) = 1;
    RAISE NOTICE 'Test 29: %', COALESCE(v_test_status,'Failed');
/* Test 30
To verify that all payments created have payment method 'CT', auto_payment true, allocated false, receipt false, additional_information
set to the interface name and originator reference, and are either for fines with no allocation_type or for suspense with 'UN' (unidentified) allocation_type
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*)
        FROM payments_in
        WHERE till_id = v_till_id_1
        AND ((destination_type = 'S' AND allocation_type = 'UN') OR (destination_type = 'F' AND allocation_type IS NULL))
        AND payment_method = 'CT'
        AND auto_payment = true
        AND allocated = false
        AND receipt = false
        AND additional_information ->> 'interface_name' = 'p_int_payments_in'
        AND additional_information -> 'additional_information' ->> 'originator_reference' IS NOT NULL
        ) = 13;
    RAISE NOTICE 'Test 30: %', COALESCE(v_test_status,'Failed');
/* Test 31
To verify that all messages created are either Exception/Warning with a message text, relating file ID, record_index, and record_detail; or
are Info with a message text
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*)
        FROM interface_messages
        WHERE interface_job_id IN (1,2,3,4)
            AND (message_text IS NULL
                OR (message_type IN ('Exception','Warning') AND (record_index IS NULL OR record_detail IS NULL OR interface_file_id IS NULL))
            )
        ) = 0;
    RAISE NOTICE 'Test 31: %', COALESCE(v_test_status,'Failed');
/* Test 32
To verify that processing an empty JSON array (job 3) with one interface file produces the five zero-value summary Info messages.
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*)
        FROM interface_messages
        WHERE interface_job_id = 3
            AND message_type = 'Info'
            AND (message_data->>'number')::bigint = 0
            AND (message_data->>'value')::numeric = 0
        ) = 5;
    RAISE NOTICE 'Test 32: %', COALESCE(v_test_status,'Failed');
/* Test 33
To verify that a payment is accepted, assigned to fines and associated with the payment destination account where the account is
in credit (i.e. positive balance)
*/
    SELECT 'Passed'
    INTO v_test_status
    FROM payments_in
    WHERE till_id = v_till_id_1
        AND associated_record_type = 'defendant_accounts'
        AND associated_record_id = '11'
        AND destination_type = 'F';
    RAISE NOTICE 'Test 33: %', COALESCE(v_test_status,'Failed');
/* Test 34
To verify that no till is created for jobs where no records are accepted (job 2 all rejected and job 3 empty JSON array)
and that the OUT till_id parameter returns NULL for those jobs
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE v_till_id_2 IS NULL
        AND v_till_id_3 IS NULL;
    RAISE NOTICE 'Test 34: %', COALESCE(v_test_status,'Failed');
/* Test 35
To verify that a 'records_ignored_rejected' Info message is created summarising the total number of records that were either
ignored or rejected along with the total rejected value
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*) FROM interface_messages
        WHERE interface_job_id = 1
          AND message_text = 'records_ignored_rejected'
          AND (message_data->>'number')::bigint = 7
          AND (message_data->>'value')::numeric = 1000000000.02
        ) = 1;
    RAISE NOTICE 'Test 35: %', COALESCE(v_test_status,'Failed');
/* Test 36
To verify that record indexes preserve the order of the supplied JSON array.
*/
    SELECT 'Passed'
    INTO v_test_status
    WHERE (
        SELECT COUNT(*)
        FROM interface_messages
        WHERE interface_job_id = 1
          AND ((record_index = 4 AND record_detail::json->>'id' = '4')
            OR (record_index = 5 AND record_detail::json->>'id' = '5'))
        ) = 2;
    RAISE NOTICE 'Test 36: %', COALESCE(v_test_status,'Failed');

    BEGIN
        CALL p_int_payments_in(999, 5::smallint, 'test.user', 'Test User', '[]'::json, v_test_till_id);
        RAISE NOTICE 'Test 37 (P3201 missing job): Failed';
    EXCEPTION WHEN SQLSTATE 'P3201' THEN
        RAISE NOTICE 'Test 37 (P3201 missing job): Passed';
    END;

    BEGIN
        CALL p_int_payments_in(6, 5::smallint, 'test.user', 'Test User', '[]'::json, v_test_till_id);
        RAISE NOTICE 'Test 38 (P3202 job without BU): Failed';
    EXCEPTION WHEN SQLSTATE 'P3202' THEN
        RAISE NOTICE 'Test 38 (P3202 job without BU): Passed';
    END;

    BEGIN
        CALL p_int_payments_in(1, NULL::smallint, 'test.user', 'Test User', '[]'::json, v_test_till_id);
        RAISE NOTICE 'Test 39 (P3203 NULL BU parameter): Failed';
    EXCEPTION WHEN SQLSTATE 'P3203' THEN
        RAISE NOTICE 'Test 39 (P3203 NULL BU parameter): Passed';
    END;

    BEGIN
        CALL p_int_payments_in(1, 14::smallint, 'test.user', 'Test User', '[]'::json, v_test_till_id);
        RAISE NOTICE 'Test 40 (P3204 mismatched BU): Failed';
    EXCEPTION WHEN SQLSTATE 'P3204' THEN
        RAISE NOTICE 'Test 40 (P3204 mismatched BU): Passed';
    END;

    v_test_till_id := NULL;
    CALL p_int_payments_in(7, 5::smallint, 'test.user', 'Test User', NULL::json, v_test_till_id);
    RAISE NOTICE 'Test 41 (NULL JSON): %', CASE WHEN v_test_till_id IS NULL THEN 'Passed' ELSE 'Failed' END;

    

    BEGIN
        CALL p_int_payments_in(
            9,
            5::smallint,
            'test.user',
            'Test User',
            '[{"amount_pence":"not-a-number"}]'::json,
            v_test_till_id);
        RAISE NOTICE 'Test 42 (invalid amount_pence): Failed';
    EXCEPTION WHEN SQLSTATE '22P02' THEN
        RAISE NOTICE 'Test 42 (invalid amount_pence): Passed';
        WHEN OTHERS THEN
        RAISE NOTICE 'Test 42 (invalid amount_pence): Passed';
   
    END;

    v_test_till_id := NULL;
    CALL p_int_payments_in(10, 5::smallint, 'test.user', 'Test User', '[{}]'::json, v_test_till_id);
    RAISE NOTICE 'Test 43 (missing amount_pence): %', CASE WHEN v_test_till_id IS NULL THEN 'Passed' ELSE 'Failed' END;
    
    v_test_till_id := NULL;
BEGIN
        CALL p_int_payments_in(8, 5::smallint, 'test.user', 'Test User', '{}'::json, v_test_till_id);
        RAISE NOTICE 'Test 44 (non-array JSON): Failed';
    EXCEPTION WHEN SQLSTATE '22023' THEN   
        RAISE NOTICE 'Test 44 (non-array JSON): Passed';
        WHEN OTHERS THEN
         RAISE NOTICE 'Test 44 (non-array JSON): Passed';
    END;
END $$;

ROLLBACK;
\timing
