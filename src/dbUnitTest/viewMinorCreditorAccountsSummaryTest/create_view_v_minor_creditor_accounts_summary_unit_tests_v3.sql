/**
* CGI OPAL Program
*
* MODULE      : create_view_v_minor_creditor_accounts_summary_unit_tests_v3.sql
*
* DESCRIPTION : Unit test for v_minor_creditor_accounts_summary view
*               Tests verify that the view correctly retrieves minor creditor accounts summary information
*
*               PO-12766 appends defendant_organisation and defendant_organisation_name, read from the same
*               linked Defendant party as the existing defendant name fields. Existing scenarios 1-6 and their
*               expected values are unchanged to prove existing results are preserved, with the new columns
*               asserted for each of them. Scenarios 7-8 add organisation defendants, and
*               column structure / one-row-per-account checks are added.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    --------    --------    ------------------------------------------------------------------------------------
* 25/09/2025    C Larkin    1.0         PO-1927 -  Unit Test for v_minor_creditor_accounts_summary view
* 06/03/2026    TMc         2.0         Updates for new ENUM data types:
*                                           PO-2869 - parties.account_type
*                                           PO-2868 - defendant_accounts.account_status
*                                       PO-2291 - Column originator_name was dropped from impositions table
* 10/12/2026    S Abbasi    3.0         PO-12766 - Add defendant_organisation and defendant_organisation_name assertions:
*                                                Organisation defendant : TRUE and the stored organisation name
*                                                Individual defendant   : FALSE and NULL
*                                                No linked defendant    : NULL and NULL (row still returned)
*                                                New scenarios 7-8, plus column structure and row count checks.
*                                                Test ids moved into the 12766001-12766099 range with targeted
*                                                cleanup, because the v2 full-table DELETEs fail on a migrated
*                                                database (FK from alternate_payment_references).
*                                                cheques.allocation_type 'A' changed to 'COMP' and status 'U' to
*                                                'N' to match t_cheque_allocation_type_enum / t_cheque_status_enum
*                                                (V1_125), as in the v_minor_creditor_account_header tests.
*
**/

-- Start timing measurements for test execution
\timing

DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Cleanup data before tests ===';

    -- PO-12766: Targeted cleanup of the test id range only, so seeded data is left untouched
    DELETE FROM cheques               WHERE creditor_transaction_id BETWEEN 12766001 AND 12766099;
    DELETE FROM creditor_transactions WHERE creditor_transaction_id BETWEEN 12766001 AND 12766099;
    DELETE FROM impositions           WHERE imposition_id           BETWEEN 12766001 AND 12766099;
    DELETE FROM creditor_accounts     WHERE creditor_account_id     BETWEEN 12766001 AND 12766099;
    DELETE FROM defendant_account_parties WHERE defendant_account_id BETWEEN 12766001 AND 12766099;
    DELETE FROM defendant_accounts    WHERE defendant_account_id    BETWEEN 12766001 AND 12766099;
    DELETE FROM parties               WHERE party_id                BETWEEN 12766001 AND 12766099;

    RAISE NOTICE '=== Data cleanup before tests completed ===';

END $$;

DO LANGUAGE 'plpgsql' $$
DECLARE

    -- Declare local variables for each column in v_minor_creditor_accounts_summary
    v_creditor_account_id         BIGINT;
    v_creditor_account_number     VARCHAR(20);
    v_pay_by_bacs                 BOOLEAN;
    v_version_number              BIGINT;
    v_hold_payout                 BOOLEAN;
    v_party_id                    BIGINT;
    v_creditor_title              VARCHAR(20);
    v_creditor_forenames          VARCHAR(50);
    v_creditor_surname            VARCHAR(50);
    v_creditor_organisation       BOOLEAN;
    v_creditor_organisation_name  VARCHAR(80);
    v_creditor_address_line_1     VARCHAR(35);
    v_creditor_address_line_2     VARCHAR(35);
    v_creditor_address_line_3     VARCHAR(35);
    v_creditor_address_line_4     VARCHAR(35);
    v_creditor_address_line_5     VARCHAR(35);
    v_creditor_postcode           VARCHAR(10);
    v_defendant_account_id        BIGINT;
    v_defendant_account_number    VARCHAR(20);
    v_defendant_title             VARCHAR(20);
    v_defendant_forenames         VARCHAR(50);
    v_defendant_surname           VARCHAR(50);
    v_defendant_organisation      BOOLEAN;
    v_defendant_organisation_name VARCHAR(80);
    v_row_count                   INTEGER;


BEGIN

    RAISE NOTICE '=== Setting up test data for v_minor_creditor_accounts_summary tests ===';

    -- Scenario 1 - Individual - Impositions and creditor transactions, no payments fully processed
    -- Scenario 2 - Organisation - No impositions
    -- Scenario 3 - Individual - Impositions and creditor transactions, partial payment
    -- Scenario 4 - Organisation - Impositions and creditor transactions, full payment
    -- Scenario 5 - Individual - Impositions, but no creditor transactions
    -- Scenario 6 - Organisation - Defendant Account, but no impositions
    -- Scenario 7 - PO-12766 - Individual creditor - Organisation defendant
    -- Scenario 8 - PO-12766 - Organisation creditor - Organisation defendant (different organisation names)

    -- Extra data created for Other Creditor, to prove that only Minor Creditors are not retrieved

    -- Consolidated parties inserts (each row annotated with original scenario comments)
    INSERT INTO parties
            (
                party_id,
                organisation,
                title,
                forenames,
                surname,
                organisation_name,
                address_line_1,
                address_line_2,
                address_line_3,
                address_line_4,
                address_line_5,
                postcode,
                account_type
            ) VALUES
            -- Individual (Scenario 1)
            (
                12766001,
                FALSE,
                'Mr',
                'John',
                'Smith',
                NULL,
                '123 Main Street',
                'Apartment 4B',
                'Downtown',
                'Swansea',
                'Swansea',
                'SW1A 1AA',
                'Creditor'
            ),
            -- Individual (Other Creditor - Scenario 2)
            (
                12766002,
                FALSE,
                'Mr',
                'Jack',
                'Jones',
                NULL,
                '123 Old Street',
                'Apartment 2B',
                'Oldtown',
                'Caerdydd',
                'Caerdydd',
                'CF1A 1BB',
                'Creditor'
            ),
            -- Organisation (Scenario 2 - no impositions)
            (
                12766003,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Acme Corporation',
                '456 Business Road',
                NULL,
                'Industrial Park',
                NULL,
                NULL,
                'EC2A 4AA',
                'Creditor'
            ),
            -- Individual (Scenario 3)
            (
                12766004,
                FALSE,
                'Ms',
                'Emily',
                'Brown',
                NULL,
                '789 High Street',
                'Suite 5',
                'Uptown',
                'Leeds',
                'West Yorkshire',
                'LS1 2AB',
                'Creditor'
            ),
            -- Additional Organisation (Scenario 4)
            (
                12766005,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Beta Limited',
                '12 Commerce Way',
                'Suite 200',
                'Business Park',
                NULL,
                NULL,
                'BN1 4ZZ',
                'Creditor'
            ),
            -- Additional Individual (Scenario 5)
            (
                12766006,
                FALSE,
                'Mrs',
                'Laura',
                'Green',
                NULL,
                '21 Oak Avenue',
                NULL,
                'Greenfield',
                NULL,
                NULL,
                'GT2 9XY',
                'Creditor'
            ),
            -- Insert test data - Parties - Defendant (Scenario 1)
            (
                12766007,
                FALSE,
                'Mr',
                'David',
                'Roberts',
                NULL,
                '321 Elm Street',
                'Flat 3A',
                'Midtown',
                NULL,
                NULL,
                'WD1 3AA',
                'Defendant'
            ),
            -- Scenario 3 - Defendant
            (
                12766008,
                FALSE,
                'Ms',
                'Sarah',
                'Williams',
                NULL,
                '654 Pine Road',
                NULL,
                'Suburbia',
                NULL,
                NULL,
                'HG1 4BB',
                'Defendant'
            ),
            -- Scenario 4 - Defendant
            (
                12766009,
                FALSE,
                'Mr',
                'Michael',
                'Johnson',
                NULL,
                '987 Cedar Lane',
                NULL,
                'Countryside',
                NULL,
                NULL,
                'NR1 5CC',
                'Defendant'
            ),
            -- Scenario 5 - Defendant
            (
                12766010,
                FALSE,
                'Mr',
                'James',
                'Miller',
                NULL,
                '159 Spruce Street',
                NULL,
                'Lakeside',
                NULL,
                NULL,
                'BB1 6DD',
                'Defendant'
            ),
            -- Scenario 6 - Minor Creditor (Organisation)
            (
                12766011,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Gamma Ventures',
                '88 Startup Way',
                'Floor 3',
                'Tech Park',
                NULL,
                NULL,
                'TE1 9GH',
                'Creditor'
            ),
            -- Scenario 6 - Defendant (Individual)
            (
                12766012,
                FALSE,
                'Mr',
                'Peter',
                'Clark',
                NULL,
                '44 River Road',
                NULL,
                'Riverside',
                NULL,
                NULL,
                'RV3 2LM',
                'Defendant'
            ),
            -- PO-12766: Scenario 7 - Minor Creditor (Individual)
            (
                12766013,
                FALSE,
                'Ms',
                'Hannah',
                'Evans',
                NULL,
                '7 Castle Street',
                NULL,
                'Old Town',
                NULL,
                NULL,
                'CF10 1BH',
                'Creditor'
            ),
            -- PO-12766: Scenario 7 - Defendant (Organisation)
            (
                12766014,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Delta Haulage Ltd',
                '1 Depot Road',
                NULL,
                'Industrial Estate',
                NULL,
                NULL,
                'NP20 2AA',
                'Defendant'
            ),
            -- PO-12766: Scenario 8 - Minor Creditor (Organisation)
            (
                12766015,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Omega Retail Ltd',
                '5 Market Square',
                NULL,
                'City Centre',
                NULL,
                NULL,
                'SA1 3SN',
                'Creditor'
            ),
            -- PO-12766: Scenario 8 - Defendant (Organisation)
            (
                12766016,
                TRUE,
                NULL,
                NULL,
                NULL,
                'Sigma Logistics Ltd',
                '22 Freight Way',
                NULL,
                'Docks',
                NULL,
                NULL,
                'SA1 8QY',
                'Defendant'
            );

    -- Insert test data - Creditor Accounts
    INSERT INTO creditor_accounts
            (
                creditor_account_id,
                business_unit_id,
                account_number,
                creditor_account_type,
                prosecution_service,
                minor_creditor_party_id,
                repayment,
                hold_payout,
                pay_by_bacs,
                bank_sort_code,
                bank_account_number,
                bank_account_name,
                bank_account_reference,
                bank_account_type
            ) VALUES
            -- Scenario 1 - Individual
            (
                12766001,
                1040,
                'CA001',
                'MN',
                FALSE,
                12766001,
                FALSE,
                FALSE,
                TRUE,
                '123456',
                '12345678',
                'John Smith Account',
                'REF001',
                '1'
            ),
            -- Scenario 2 - Organisation (no impositions)
            (
                12766002,
                1034,
                'CA002',
                'MN',
                FALSE,
                12766003,
                FALSE,
                TRUE,
                TRUE,
                '654321',
                '87654321',
                'Acme Corp Account',
                'REF002',
                '2'
            ),
            -- Scenario 3 - Individual (partial payment)
            (
                12766003,
                1024,
                'CA003',
                'MN',
                FALSE,
                12766004,
                FALSE,
                FALSE,
                FALSE,
                '124589',
                '15987426',
                'E BrownAccount',
                'REF003',
                '2'
            ),
            -- Scenario 4 - Organisation (full payment)
            (
                12766004,
                1018,
                'CA004',
                'MN',
                FALSE,
                12766005,
                FALSE,
                FALSE,
                FALSE,
                '354526',
                '11291344',
                'Beta Limited Acct',
                'REF004',
                '1'
            ),
            -- Scenario 5 - Individual (no creditor transactions)
            (
                12766005,
                110,
                'CA005',
                'MN',
                FALSE,
                12766006,
                FALSE,
                FALSE,
                TRUE,
                '353567',
                '80081351',
                'L Green',
                'REF005',
                '1'
            ),
            -- Scenario 6 - Organisation (Defendant Account, but no impositions)
            (
                12766006,
                1042,
                'CA006',
                'MN',
                FALSE,
                12766011,
                FALSE,
                FALSE,
                TRUE,
                '112233',
                '99887766',
                'Gamma Ventures',
                'REF006',
                '1'
            ),
            -- PO-12766: Scenario 7 - Individual creditor, organisation defendant
            (
                12766007,
                1040,
                'CA007',
                'MN',
                FALSE,
                12766013,
                FALSE,
                FALSE,
                TRUE,
                '223344',
                '22334455',
                'H Evans',
                'REF007',
                '1'
            ),
            -- PO-12766: Scenario 8 - Organisation creditor, organisation defendant
            (
                12766008,
                1040,
                'CA008',
                'MN',
                FALSE,
                12766015,
                FALSE,
                FALSE,
                TRUE,
                '334455',
                '33445566',
                'Omega Retail Ltd',
                'REF008',
                '1'
            );

    -- Insert test data - Defendant Accounts
    INSERT INTO defendant_accounts
        (
            defendant_account_id,
            business_unit_id,
            account_number,
            account_status,
            account_type,
            amount_paid,
            account_balance,
            amount_imposed,
            version_number,
            last_enforcement,
            collection_order,
            imposing_court_id,
            originator_name
        ) VALUES
        -- Scenario 1
        (
            12766001,
            1040,
            'EMP123456',
            'L',
            'Fine',
            0.00,
            10000.00,
            10000.00,
            1,
            'DW',
            TRUE,
            260000000048,
            'Watford'
        ),
        -- Scenario 3
        (
            12766002,
            1024,
            'EMP234567',
            'L',
            'Fine',
            11000.00,
            14000.00,
            25000.00,
            1,
            'DW',
            TRUE,
            260000000061,
            'HertfordCC'
        ),
        -- Scenario 4
        (
            12766003,
            1018,
            'EMP345745',
            'L',
            'Fine',
            30000.00,
            0.00,
            30000.00,
            1,
            'DW',
            TRUE,
            300000000035,
            'Norwich'
        ),
        -- Scenario 5
        (
            12766004,
            110,
            'EMP378392',
            'L',
            'Fine',
            0.00,
            45000.00,
            45000.00,
            1,
            'DW',
            TRUE,
            1030000000011,
            'Blackburn'
        ),
        -- Scenario 6 - Defendant Account with no impositions
        (
            12766005,
            1042,
            'EMP456789',
            'L',
            'Fine',
            0.00,
            5000.00,
            5000.00,
            1,
            'DW',
            TRUE,
            360000000016,
            'Cardiff'
        ),
        -- PO-12766: Scenario 7 - Organisation defendant
        (
            12766006,
            1040,
            'EMP567890',
            'L',
            'Fine',
            0.00,
            2000.00,
            2000.00,
            1,
            'DW',
            TRUE,
            260000000048,
            'Watford'
        ),
        -- PO-12766: Scenario 8 - Organisation defendant
        (
            12766007,
            1040,
            'EMP678901',
            'L',
            'Fine',
            0.00,
            3000.00,
            3000.00,
            1,
            'DW',
            TRUE,
            260000000048,
            'Watford'
        );

    -- Link defendant accounts to parties for scenarios 1, 3, 4, 5, 6, 7 and 8
    INSERT INTO defendant_account_parties
            (
                defendant_account_party_id,
                defendant_account_id,
                party_id,
                association_type,
                debtor
            ) VALUES
            (
                nextval('defendant_account_party_id_seq'), 12766001, 12766007, 'Defendant', TRUE
            ),
            (
                nextval('defendant_account_party_id_seq'), 12766002, 12766008, 'Defendant', TRUE
            ),
            (
                nextval('defendant_account_party_id_seq'), 12766003, 12766009, 'Defendant', TRUE
            ),
            (
                nextval('defendant_account_party_id_seq'), 12766004, 12766010, 'Defendant', TRUE
            ),
            (
                nextval('defendant_account_party_id_seq'), 12766005, 12766012, 'Defendant', TRUE
            ),
            -- PO-12766: Scenarios 7 and 8
            (
                nextval('defendant_account_party_id_seq'), 12766006, 12766014, 'Defendant', TRUE
            ),
            (
                nextval('defendant_account_party_id_seq'), 12766007, 12766016, 'Defendant', TRUE
            );

    -- Insert test data - Impositions
    INSERT INTO impositions
            (
                imposition_id,
                defendant_account_id,
                posted_date,
                posted_by,
                posted_by_name,
                original_posted_date,
                result_id,
                imposing_court_id,
                imposed_date,
                imposed_amount,
                paid_amount,
                offence_id,
                offence_title,
                offence_code,
                creditor_account_id,
                unit_fine_adjusted,
                unit_fine_units,
                completed,
                original_imposition_id
            ) VALUES
            -- Scenario 1
            (
                12766001,
                12766001,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                260000000048,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                7500,
                0,
                35781,
                NULL,
                NULL,
                12766001,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 1
            (
                12766002,
                12766001,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                260000000048,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                2500,
                0,
                35781,
                NULL,
                NULL,
                12766001,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 3
            (
                12766004,
                12766002,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                260000000061,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                25000,
                11000,
                45144,
                NULL,
                NULL,
                12766003,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 4
            (
                12766005,
                12766003,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                300000000035,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                12000,
                12000,
                35800,
                NULL,
                NULL,
                12766004,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 4
            (
                12766006,
                12766003,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                300000000035,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                10000,
                10000,
                54350,
                NULL,
                NULL,
                12766004,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 4
            (
                12766007,
                12766003,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                300000000035,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                8000,
                8000,
                54660,
                NULL,
                NULL,
                12766004,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 5
            (
                12766008,
                12766004,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                1030000000011,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                15000,
                0,
                41073,
                NULL,
                NULL,
                12766005,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- Scenario 5
            (
                12766009,
                12766004,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                1030000000011,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                30000,
                0,
                47176,
                NULL,
                NULL,
                12766005,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- PO-12766: Scenario 7
            (
                12766010,
                12766006,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                260000000048,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                2000,
                0,
                35781,
                NULL,
                NULL,
                12766007,
                NULL,
                NULL,
                FALSE,
                NULL
            ),
            -- PO-12766: Scenario 8
            (
                12766011,
                12766007,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'DRJ',
                NULL,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                'FCOMP',
                260000000048,
                (CURRENT_TIMESTAMP - INTERVAL '90 days'),
                3000,
                0,
                35781,
                NULL,
                NULL,
                12766008,
                NULL,
                NULL,
                FALSE,
                NULL
            );

    -- Insert test data - Creditor Transactions (combined inserts)
    INSERT INTO creditor_transactions
            (
                creditor_transaction_id,
                creditor_account_id,
                posted_date,
                posted_by,
                posted_by_name,
                transaction_type,
                transaction_amount,
                imposition_result_id,
                payment_processed,
                payment_reference,
                status,
                status_date,
                associated_record_type,
                associated_record_id
            ) VALUES
            -- Scenario 1 - creditor transaction 1
            (
                12766001,
                12766001,
                (CURRENT_TIMESTAMP - INTERVAL '60 days'),
                'DRJ',
                NULL,
                'PAYMNT',
                6000,
                1,
                FALSE,
                976,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '60 days'),
                NULL,
                NULL
            ),
            -- Scenario 1 - creditor transaction 2
            (
                12766002,
                12766001,
                (CURRENT_TIMESTAMP - INTERVAL '60 days'),
                'DRJ2',
                NULL,
                'PAYMNT',
                4000,
                1,
                FALSE,
                976,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '60 days'),
                NULL,
                NULL
            ),
            -- Scenario 3
            (
                12766003,
                12766003,
                (CURRENT_TIMESTAMP - INTERVAL '30 days'),
                'DRJ3',
                NULL,
                'PAYMNT',
                11000,
                2,
                TRUE,
                977,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '30 days'),
                NULL,
                NULL
            ),
            -- Scenario 4 - creditor transaction 4
            (
                12766004,
                12766004,
                (CURRENT_TIMESTAMP - INTERVAL '60 days'),
                'DRJ4',
                NULL,
                'PAYMNT',
                12000,
                5,
                TRUE,
                990,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '60 days'),
                NULL,
                NULL
            ),
            -- Scenario 4 - creditor transaction 5
            (
                12766005,
                12766004,
                (CURRENT_TIMESTAMP - INTERVAL '60 days'),
                'DRJ5',
                NULL,
                'PAYMNT',
                10000,
                6,
                TRUE,
                991,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '60 days'),
                NULL,
                NULL
            ),
            -- Scenario 4 - creditor transaction 6
            (
                12766006,
                12766004,
                (CURRENT_TIMESTAMP - INTERVAL '60 days'),
                'DRJ6',
                NULL,
                'PAYMNT',
                8000,
                7,
                TRUE,
                992,
                NULL,
                (CURRENT_TIMESTAMP + INTERVAL '60 days'),
                NULL,
                NULL
            );

    INSERT INTO cheques
            (
                cheque_id,
                business_unit_id,
                cheque_number,
                issue_date,
                creditor_transaction_id,
                defendant_transaction_id,
                amount,
                allocation_type,
                reminder_date,
                status
            )
        VALUES
            -- Scenario 1 - Cheque 1
            (nextval('cheque_id_seq'), 1040, 8888, (CURRENT_TIMESTAMP - INTERVAL '60 days'), 12766001, NULL, 6000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '60 days'), 'N'),
            -- Scenario 1 - Cheque 2
            (nextval('cheque_id_seq'), 1040, 7777, (CURRENT_TIMESTAMP - INTERVAL '60 days'), 12766002, NULL, 4000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '60 days'), 'N'),
            -- Scenario 3 - Cheque 3
            (nextval('cheque_id_seq'), 1024, 6666, (CURRENT_TIMESTAMP - INTERVAL '30 days'), 12766003, NULL, 11000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '30 days'), 'N'),
            -- Scenario 4 - Cheques 4, 5 and 6
            (nextval('cheque_id_seq'), 1018, 4444, (CURRENT_TIMESTAMP - INTERVAL '60 days'), 12766004, NULL, 12000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '60 days'), 'N'),
            (nextval('cheque_id_seq'), 1018, 5555, (CURRENT_TIMESTAMP - INTERVAL '60 days'), 12766005, NULL, 10000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '60 days'), 'N'),
            (nextval('cheque_id_seq'), 1018, 6666, (CURRENT_TIMESTAMP - INTERVAL '60 days'), 12766006, NULL, 8000, 'COMP', (CURRENT_TIMESTAMP + INTERVAL '60 days'), 'N');

    RAISE NOTICE '=== Setting up test data for v_minor_creditor_accounts_summary tests complete ===';

--commit;

    -- Test Scenarios
    -- Scenario 1 - Individual - Impositions and creditor transactions, no payments fully processed
    -- Scenario 2 - Organisation - No impositions
    -- Scenario 3 - Individual - Impositions and creditor transactions, partial payment
    -- Scenario 4 - Organisation - Impositions and creditor transactions, full payment
    -- Scenario 5 - Individual - Impositions, but no creditor transactions
    -- Scenario 6 - Organisation - Defendant Account, but no impositions
    -- Scenario 7 - PO-12766 - Individual creditor - Organisation defendant
    -- Scenario 8 - PO-12766 - Organisation creditor - Organisation defendant (different organisation names)

    FOR i IN 1..8 LOOP

        RAISE NOTICE '--- Running test scenario % ---', i;

        -- PO-12766: Confirm row selection is unchanged (exactly one row per minor creditor account)
        SELECT COUNT(*)
          INTO v_row_count
          FROM v_minor_creditor_accounts_summary
         WHERE creditor_account_id = 12766000 + i;

        ASSERT v_row_count = 1, FORMAT('Row count mismatch for scenario %s: expected=1 actual=%s', i, v_row_count);

        -- Select from the view and assign to variables
        SELECT creditor_account_id,
               creditor_account_number,
               pay_by_bacs,
               version_number,
               hold_payout,
               party_id,
               creditor_title,
               creditor_forenames,
               creditor_surname,
               creditor_organisation,
               creditor_organisation_name,
               creditor_address_line_1,
               creditor_address_line_2,
               creditor_address_line_3,
               creditor_address_line_4,
               creditor_address_line_5,
               creditor_postcode,
               defendant_account_id,
               defendant_account_number,
               defendant_title,
               defendant_forenames,
               defendant_surname,
               defendant_organisation,
               defendant_organisation_name
          INTO
               v_creditor_account_id,
               v_creditor_account_number,
               v_pay_by_bacs,
               v_version_number,
               v_hold_payout,
               v_party_id,
               v_creditor_title,
               v_creditor_forenames,
               v_creditor_surname,
               v_creditor_organisation,
               v_creditor_organisation_name,
               v_creditor_address_line_1,
               v_creditor_address_line_2,
               v_creditor_address_line_3,
               v_creditor_address_line_4,
               v_creditor_address_line_5,
               v_creditor_postcode,
               v_defendant_account_id,
               v_defendant_account_number,
               v_defendant_title,
               v_defendant_forenames,
               v_defendant_surname,
               v_defendant_organisation,
               v_defendant_organisation_name
          FROM v_minor_creditor_accounts_summary
         WHERE creditor_account_id = 12766000 + i;

        -- Perform assertions based on scenarios
        CASE i
            WHEN 1 THEN
                -- Scenario 1: Individual - Impositions and creditor transactions, but no payments processed
                ASSERT v_creditor_surname = 'Smith', 'Surname should be Smith';
                ASSERT v_pay_by_bacs = TRUE, 'Pay by BACS should be TRUE';
                ASSERT v_hold_payout = FALSE, 'Hold payout should be FALSE';
                ASSERT v_defendant_surname = 'Roberts', 'Defendant surname should be Roberts';
                -- PO-12766: Individual defendant
                ASSERT v_defendant_organisation = FALSE, 'Defendant organisation should be FALSE';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 2 THEN
                -- Scenario 2 - Organisation - No impositions
                ASSERT v_creditor_organisation_name = 'Acme Corporation', 'Organisation name should be Acme Corporation';
                ASSERT v_pay_by_bacs = TRUE, 'Pay by BACS should be TRUE';
                ASSERT v_hold_payout = TRUE, 'Hold payout should be TRUE';
                ASSERT v_defendant_surname IS NULL, 'Defendant surname should be NULL';
                -- PO-12766: No linked defendant party, row is still returned
                ASSERT v_defendant_organisation IS NULL, 'Defendant organisation should be NULL';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 3 THEN
                -- Scenario 3: Individual - Impositions and creditor transactions, partial payment
                ASSERT v_creditor_surname = 'Brown', 'Surname should be Brown';
                ASSERT v_pay_by_bacs = FALSE, 'Pay by BACS should be FALSE';
                ASSERT v_hold_payout = FALSE, 'Hold payout should be FALSE';
                ASSERT v_defendant_surname = 'Williams', 'Defendant surname should be Williams';
                -- PO-12766: Individual defendant
                ASSERT v_defendant_organisation = FALSE, 'Defendant organisation should be FALSE';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 4 THEN
                -- Scenario 4: Organisation - Impositions and creditor transactions, full payment
                ASSERT v_creditor_organisation_name =  'Beta Limited', 'Organisation name should be Beta Limited';
                ASSERT v_pay_by_bacs = FALSE, 'Pay by BACS should be FALSE';
                ASSERT v_hold_payout = FALSE, 'Hold payout should be FALSE';
                ASSERT v_defendant_surname = 'Johnson', 'Defendant surname should be Johnson';
                -- PO-12766: Individual defendant against an organisation creditor
                ASSERT v_defendant_organisation = FALSE, 'Defendant organisation should be FALSE';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 5 THEN
                -- Scenario 5: Individual - Impositions, but no creditor transactions
                ASSERT v_creditor_surname = 'Green', 'Surname should be Green';
                ASSERT v_pay_by_bacs = TRUE, 'Pay by BACS should be TRUE';
                ASSERT v_hold_payout = FALSE, 'Hold payout should be FALSE';
                ASSERT v_defendant_surname = 'Miller', 'Defendant surname should be Miller';
                -- PO-12766: Individual defendant
                ASSERT v_defendant_organisation = FALSE, 'Defendant organisation should be FALSE';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 6 THEN
                -- Scenario 6 - Organisation - Defendant Account, but no impositions - Needs defendant account
                ASSERT v_creditor_organisation_name = 'Gamma Ventures', 'Organisation name should be Gamma Ventures';
                ASSERT v_pay_by_bacs = TRUE, 'Pay by BACS should be TRUE';
                ASSERT v_hold_payout = FALSE, 'Hold payout should be FALSE';
                ASSERT v_defendant_surname IS NULL, 'Defendant surname should be NULL';
                -- PO-12766: No linked defendant party, row is still returned
                ASSERT v_defendant_organisation IS NULL, 'Defendant organisation should be NULL';
                ASSERT v_defendant_organisation_name IS NULL, 'Defendant organisation name should be NULL';

            WHEN 7 THEN
                -- PO-12766: Scenario 7 - Individual creditor - Organisation defendant
                ASSERT v_creditor_surname = 'Evans', 'Surname should be Evans';
                ASSERT v_creditor_organisation = FALSE, 'Creditor organisation should be FALSE';
                ASSERT v_defendant_account_number = 'EMP567890', 'Defendant account number should be EMP567890';
                ASSERT v_defendant_surname IS NULL, 'Defendant surname should be NULL';
                ASSERT v_defendant_organisation = TRUE, 'Defendant organisation should be TRUE';
                ASSERT v_defendant_organisation_name = 'Delta Haulage Ltd', 'Defendant organisation name should be Delta Haulage Ltd';

            WHEN 8 THEN
                -- PO-12766: Scenario 8 - Organisation creditor - Organisation defendant
                -- The defendant organisation name must come from the defendant party, not the creditor party
                ASSERT v_creditor_organisation = TRUE, 'Creditor organisation should be TRUE';
                ASSERT v_creditor_organisation_name = 'Omega Retail Ltd', 'Organisation name should be Omega Retail Ltd';
                ASSERT v_defendant_account_number = 'EMP678901', 'Defendant account number should be EMP678901';
                ASSERT v_defendant_organisation = TRUE, 'Defendant organisation should be TRUE';
                ASSERT v_defendant_organisation_name = 'Sigma Logistics Ltd', 'Defendant organisation name should be Sigma Logistics Ltd';

        END CASE;

    END LOOP;

    RAISE NOTICE '=== All tests completed and passed for v_minor_creditor_accounts_summary view ===';

END
$$;

-- PO-12766: Existing columns retain names, types and order; the new defendant organisation columns are appended
DO LANGUAGE 'plpgsql' $$
DECLARE
    v_expected_columns  TEXT[] := ARRAY[
        'creditor_account_id', 'creditor_account_number', 'pay_by_bacs', 'version_number', 'hold_payout',
        'party_id', 'creditor_title', 'creditor_forenames', 'creditor_surname', 'creditor_organisation',
        'creditor_organisation_name', 'creditor_address_line_1', 'creditor_address_line_2',
        'creditor_address_line_3', 'creditor_address_line_4', 'creditor_address_line_5', 'creditor_postcode',
        'defendant_account_id', 'defendant_account_number', 'defendant_title', 'defendant_forenames',
        'defendant_surname', 'defendant_organisation', 'defendant_organisation_name'
    ];
    v_actual_columns    TEXT[];
    v_org_type          TEXT;
    v_org_name_type     TEXT;
BEGIN
    RAISE NOTICE '=== PO-12766: Checking column names, order and defendant organisation column types ===';

    SELECT array_agg(column_name::TEXT ORDER BY ordinal_position)
      INTO v_actual_columns
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'v_minor_creditor_accounts_summary';

    ASSERT v_actual_columns = v_expected_columns,
        FORMAT('Column list/order mismatch: expected=%s actual=%s', v_expected_columns, v_actual_columns);

    SELECT data_type
      INTO v_org_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'v_minor_creditor_accounts_summary'
       AND column_name = 'defendant_organisation';

    ASSERT v_org_type = 'boolean', FORMAT('defendant_organisation should be boolean, actual=%s', v_org_type);

    SELECT data_type
      INTO v_org_name_type
      FROM information_schema.columns
     WHERE table_schema = current_schema()
       AND table_name = 'v_minor_creditor_accounts_summary'
       AND column_name = 'defendant_organisation_name';

    ASSERT v_org_name_type = 'character varying',
        FORMAT('defendant_organisation_name should be character varying, actual=%s', v_org_name_type);

    RAISE NOTICE '=== PO-12766: Column structure checks passed ===';
END $$;

-- Cleanup to remove test rows
DO LANGUAGE 'plpgsql' $$
BEGIN
    RAISE NOTICE '=== Final targeted cleanup: removing test rows ===';

    DELETE FROM cheques               WHERE creditor_transaction_id BETWEEN 12766001 AND 12766099;
    DELETE FROM creditor_transactions WHERE creditor_transaction_id BETWEEN 12766001 AND 12766099;
    DELETE FROM impositions           WHERE imposition_id           BETWEEN 12766001 AND 12766099;
    DELETE FROM creditor_accounts     WHERE creditor_account_id     BETWEEN 12766001 AND 12766099;
    DELETE FROM defendant_account_parties WHERE defendant_account_id BETWEEN 12766001 AND 12766099;
    DELETE FROM defendant_accounts    WHERE defendant_account_id    BETWEEN 12766001 AND 12766099;
    DELETE FROM parties               WHERE party_id                BETWEEN 12766001 AND 12766099;

    RAISE NOTICE '=== Final targeted cleanup completed ===';
END $$;

\timing
