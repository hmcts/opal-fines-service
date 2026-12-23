\set ON_ERROR_STOP on
\timing on

/**
* OPAL Program
*
* MODULE      : p_insert_document_instances_common_unit_tests.sql
*
* DESCRIPTION : Unit tests for p_insert_document_instances_common.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ----------------------------------------------------------------------------------------------
* 03/12/2026    TMc         1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                       PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
*
**/

BEGIN;

DO $tests$
DECLARE
    v_business_unit_id            document_instances.business_unit_id%TYPE;
    v_document_id                 document_instances.document_id%TYPE := 'FINOT';
    v_expected_template_name      documents.template_name%TYPE;
    v_document_instance_id        document_instances.document_instance_id%TYPE;
    v_failed_document_instance_id document_instances.document_instance_id%TYPE;
    v_invalid_business_unit_id    document_instances.business_unit_id%TYPE;
    v_requested_at                document_instances.requested_at%TYPE := TIMESTAMP '2026-12-03 10:30:00';
    v_subject_account_id          document_instances.document_subject_account_id%TYPE := 99000000000001;
    v_parameter_values            document_instances.document_parameters_values%TYPE := '{"test":true}'::JSON;
    v_count                       INTEGER;
    v_column_name                 TEXT;
    v_constraint_name             TEXT;
    v_failures                    TEXT[] := ARRAY[]::TEXT[];
    v_sqlstate                    TEXT;
BEGIN
    -- TEST 1: The procedure exists.
    RAISE NOTICE '=== TEST 1: Verify the procedure exists ===';

    SELECT COUNT(*)
      INTO v_count
      FROM pg_proc p
      JOIN pg_namespace n ON n.oid = p.pronamespace
     WHERE n.nspname = 'public'
       AND p.proname = 'p_insert_document_instances_common'
       AND p.prokind = 'p';

    ASSERT v_count = 1,
           'p_insert_document_instances_common should exist as a procedure';

    RAISE NOTICE 'TEST 1 passed';

    -- TEST 2: Insert a Document Instance and verify the resulting row.
    RAISE NOTICE '=== TEST 2: Insert and verify a Document Instance ===';

    BEGIN
        v_business_unit_id := NULL;
        v_document_instance_id := NULL;

        -- Use stable reference data already required by the migrated application schema.
        SELECT template_name
          INTO STRICT v_expected_template_name
          FROM documents
         WHERE document_id = v_document_id;

        SELECT business_unit_id
          INTO v_business_unit_id
          FROM business_units
         ORDER BY business_unit_id
         LIMIT 1;

        IF v_business_unit_id IS NULL THEN
            RAISE EXCEPTION 'FIXTURE ERROR: business_units must contain at least one row';
        END IF;

        CALL p_insert_document_instances_common(
            pi_document_id => v_document_id,
            pi_business_unit_id => v_business_unit_id,
            pi_requested_by => 'PO11361-TEST',
            pi_requested_by_name => 'Document Instance Unit Test',
            pi_requested_at => v_requested_at,
            pi_associated_record_type => 'defendant_accounts',
            pi_associated_record_id => v_subject_account_id::VARCHAR,
            pi_document_parameters_values => v_parameter_values,
            pi_source => 'NOT_ENFORCEMENT',
            pi_status => 'New',
            po_document_instance_id => v_document_instance_id
        );

        ASSERT v_document_instance_id IS NOT NULL,
               'The procedure should return a Document Instance ID';

        ASSERT EXISTS (
            SELECT 1
              FROM document_instances di
             WHERE di.document_instance_id = v_document_instance_id
               AND di.document_id = v_document_id
               AND di.business_unit_id = v_business_unit_id
               AND di.requested_by = 'PO11361-TEST'
               AND di.requested_by_name = 'Document Instance Unit Test'
               AND di.requested_at = v_requested_at
               AND di.associated_record_type = 'defendant_accounts'
               AND di.associated_record_id = v_subject_account_id::VARCHAR
               AND di.document_parameters_values::TEXT = v_parameter_values::TEXT
               AND di.source = 'NOT_ENFORCEMENT'
               AND di.template_name = v_expected_template_name
               AND di.location_uuid IS NULL
               AND di.generated_at IS NULL
               AND di.downloaded_by IS NULL
               AND di.downloaded_by_name IS NULL
               AND di.downloaded_at IS NULL
               AND di.pdpl_json IS NULL
               AND di.document_subject_account_id IS NULL
               AND di.batch_number IS NULL
        ), 'The inserted Document Instance should contain the supplied, derived, and NULL values';

        RAISE NOTICE 'TEST 2 passed';
    EXCEPTION
        WHEN OTHERS THEN
            v_failures := array_append(v_failures, FORMAT('TEST 2 [%s]: %s', SQLSTATE, SQLERRM));
            RAISE WARNING 'TEST 2 failed [%]: %', SQLSTATE, SQLERRM;
    END;

    -- TEST 3: A missing Document reference should propagate the SELECT INTO STRICT exception.
    RAISE NOTICE '=== TEST 3: Verify a missing Document raises P0002 ===';

    BEGIN
        v_business_unit_id := NULL;
        v_failed_document_instance_id := NULL;
        v_sqlstate := NULL;

        SELECT business_unit_id
          INTO v_business_unit_id
          FROM business_units
         ORDER BY business_unit_id
         LIMIT 1;

        IF v_business_unit_id IS NULL THEN
            RAISE EXCEPTION 'FIXTURE ERROR: business_units must contain at least one row';
        END IF;

        BEGIN
            CALL p_insert_document_instances_common(
                pi_document_id => 'NO_SUCH_DOC',
                pi_business_unit_id => v_business_unit_id,
                pi_requested_by => 'PO11361-TEST',
                pi_requested_by_name => 'Document Instance Unit Test',
                pi_requested_at => v_requested_at,
                pi_associated_record_type => 'defendant_accounts',
                pi_associated_record_id => v_subject_account_id::VARCHAR,
                pi_document_parameters_values => NULL,
                pi_source => 'NOT_ENFORCEMENT',
                pi_status => 'New',
                po_document_instance_id => v_failed_document_instance_id
            );
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS v_sqlstate = RETURNED_SQLSTATE;
        END;

        ASSERT v_sqlstate = 'P0002',
               FORMAT('A missing Document should propagate P0002, received %s', v_sqlstate);

        RAISE NOTICE 'TEST 3 passed';
    EXCEPTION
        WHEN OTHERS THEN
            v_failures := array_append(v_failures, FORMAT('TEST 3 [%s]: %s', SQLSTATE, SQLERRM));
            RAISE WARNING 'TEST 3 failed [%]: %', SQLSTATE, SQLERRM;
    END;

    -- TEST 4: A NULL value for a NOT NULL field should propagate a not-null violation.
    RAISE NOTICE '=== TEST 4: Reject NULL for a NOT NULL field ===';

    BEGIN
        v_column_name := NULL;
        v_failed_document_instance_id := NULL;
        v_sqlstate := NULL;

        BEGIN
            CALL p_insert_document_instances_common(
                pi_document_id => v_document_id,
                pi_business_unit_id => NULL,
                pi_requested_by => 'PO11361-TEST',
                pi_requested_by_name => 'Document Instance Unit Test',
                pi_requested_at => v_requested_at,
                pi_associated_record_type => 'defendant_accounts',
                pi_associated_record_id => v_subject_account_id::VARCHAR,
                pi_document_parameters_values => NULL,
                pi_source => 'NOT_ENFORCEMENT',
                pi_status => 'New',
                po_document_instance_id => v_failed_document_instance_id
            );
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS
                    v_sqlstate = RETURNED_SQLSTATE,
                    v_column_name = COLUMN_NAME;
        END;

        ASSERT v_sqlstate = '23502',
               FORMAT('A NULL business_unit_id should propagate 23502, received %s', v_sqlstate);
        ASSERT v_column_name = 'business_unit_id',
               FORMAT('The not-null violation should identify business_unit_id, received %s', v_column_name);

        RAISE NOTICE 'TEST 4 passed';
    EXCEPTION
        WHEN OTHERS THEN
            v_failures := array_append(v_failures, FORMAT('TEST 4 [%s]: %s', SQLSTATE, SQLERRM));
            RAISE WARNING 'TEST 4 failed [%]: %', SQLSTATE, SQLERRM;
    END;

    -- TEST 5: An enum value excluded by the check constraint should propagate a check violation.
    RAISE NOTICE '=== TEST 5: Reject an associated record type excluded by the check constraint ===';

    BEGIN
        v_business_unit_id := NULL;
        v_constraint_name := NULL;
        v_failed_document_instance_id := NULL;
        v_sqlstate := NULL;

        SELECT business_unit_id
          INTO v_business_unit_id
          FROM business_units
         ORDER BY business_unit_id
         LIMIT 1;

        IF v_business_unit_id IS NULL THEN
            RAISE EXCEPTION 'FIXTURE ERROR: business_units must contain at least one row';
        END IF;

        BEGIN
            CALL p_insert_document_instances_common(
                pi_document_id => v_document_id,
                pi_business_unit_id => v_business_unit_id,
                pi_requested_by => 'PO11361-TEST',
                pi_requested_by_name => 'Document Instance Unit Test',
                pi_requested_at => v_requested_at,
                pi_associated_record_type => 'creditor_accounts',
                pi_associated_record_id => v_subject_account_id::VARCHAR,
                pi_document_parameters_values => NULL,
                pi_source => 'NOT_ENFORCEMENT',
                pi_status => 'New',
                po_document_instance_id => v_failed_document_instance_id
            );
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS
                    v_sqlstate = RETURNED_SQLSTATE,
                    v_constraint_name = CONSTRAINT_NAME;
        END;

        ASSERT v_sqlstate = '23514',
               FORMAT('An excluded associated_record_type should propagate 23514, received %s', v_sqlstate);
        ASSERT v_constraint_name = 'di_ass_record_type_cc',
               FORMAT('The check violation should identify di_ass_record_type_cc, received %s', v_constraint_name);

        RAISE NOTICE 'TEST 5 passed';
    EXCEPTION
        WHEN OTHERS THEN
            v_failures := array_append(v_failures, FORMAT('TEST 5 [%s]: %s', SQLSTATE, SQLERRM));
            RAISE WARNING 'TEST 5 failed [%]: %', SQLSTATE, SQLERRM;
    END;

    -- TEST 6: An unknown business unit should propagate a foreign-key violation.
    RAISE NOTICE '=== TEST 6: Reject an unknown business unit foreign key ===';

    BEGIN
        v_constraint_name := NULL;
        v_failed_document_instance_id := NULL;
        v_invalid_business_unit_id := NULL;
        v_sqlstate := NULL;

        SELECT candidate
          INTO v_invalid_business_unit_id
          FROM generate_series(-32768, 32767) AS candidates(candidate)
         WHERE NOT EXISTS (
                   SELECT 1
                     FROM business_units bu
                    WHERE bu.business_unit_id = candidate
               )
         ORDER BY candidate
         LIMIT 1;

        IF v_invalid_business_unit_id IS NULL THEN
            RAISE EXCEPTION 'FIXTURE ERROR: no unused SMALLINT business_unit_id is available';
        END IF;

        BEGIN
            CALL p_insert_document_instances_common(
                pi_document_id => v_document_id,
                pi_business_unit_id => v_invalid_business_unit_id,
                pi_requested_by => 'PO11361-TEST',
                pi_requested_by_name => 'Document Instance Unit Test',
                pi_requested_at => v_requested_at,
                pi_associated_record_type => 'defendant_accounts',
                pi_associated_record_id => v_subject_account_id::VARCHAR,
                pi_document_parameters_values => NULL,
                pi_source => 'NOT_ENFORCEMENT',
                pi_status => 'New',
                po_document_instance_id => v_failed_document_instance_id
            );
        EXCEPTION
            WHEN OTHERS THEN
                GET STACKED DIAGNOSTICS
                    v_sqlstate = RETURNED_SQLSTATE,
                    v_constraint_name = CONSTRAINT_NAME;
        END;

        ASSERT v_sqlstate = '23503',
               FORMAT('An unknown business_unit_id should propagate 23503, received %s', v_sqlstate);
        ASSERT v_constraint_name = 'di_business_unit_fk',
               FORMAT('The foreign-key violation should identify di_business_unit_fk, received %s', v_constraint_name);

        RAISE NOTICE 'TEST 6 passed';
    EXCEPTION
        WHEN OTHERS THEN
            v_failures := array_append(v_failures, FORMAT('TEST 6 [%s]: %s', SQLSTATE, SQLERRM));
            RAISE WARNING 'TEST 6 failed [%]: %', SQLSTATE, SQLERRM;
    END;

    ASSERT CARDINALITY(v_failures) = 0,
           FORMAT('Unit test failures:%s- %s', CHR(10), array_to_string(v_failures, CHR(10) || '- '));

    RAISE NOTICE 'All p_insert_document_instances_common unit tests passed';
END;
$tests$;

ROLLBACK;

\echo 'p_insert_document_instances_common tests completed and rolled back'
