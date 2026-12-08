/**
* OPAL Program
*
* MODULE      : amend_documents_columns_not_null
*
* DESCRIPTION : Enforce NOT NULL on required documents catalogue columns after
*               the client decision on legacy documents and population of retained rows.
*
* VERSION HISTORY:
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 07/12/2026    TT             1.1         PO-11359 / PO-11916 - Enforce required columns with exception handling
**/

-- Guard against applying this migration while any documents still have NULLs
-- in a column that PO-11359 requires to be NOT NULL. The report identifies the
-- affected columns before the ALTER TABLE fails.
DO $migration$
DECLARE
    v_null_counts text;
    v_pg_exception_detail text;
BEGIN
    SELECT string_agg(format('%s=%s', column_name, null_count), ', ' ORDER BY column_name)
      INTO v_null_counts
    FROM (
        SELECT 'document_name'::text AS column_name, COUNT(*) AS null_count
        FROM documents WHERE document_name IS NULL
        UNION ALL
        SELECT 'document_type', COUNT(*)
        FROM documents WHERE document_type IS NULL
        UNION ALL
        SELECT 'supported_file_types', COUNT(*)
        FROM documents WHERE supported_file_types IS NULL
        UNION ALL
        SELECT 'document_subject', COUNT(*)
        FROM documents WHERE document_subject IS NULL
        UNION ALL
        SELECT 'document_category', COUNT(*)
        FROM documents WHERE document_category IS NULL
        UNION ALL
        SELECT 'document_group', COUNT(*)
        FROM documents WHERE document_group IS NULL
    ) AS nulls_by_column
    WHERE null_count > 0;

    IF v_null_counts IS NOT NULL THEN
        RAISE EXCEPTION
            'Cannot enforce documents NOT NULL constraints; NULL rows remain: %',
            v_null_counts;
    END IF;

    ALTER TABLE documents
    ALTER COLUMN document_name SET NOT NULL,
    ALTER COLUMN document_type SET NOT NULL,
    ALTER COLUMN supported_file_types SET NOT NULL,
    ALTER COLUMN document_subject SET NOT NULL,
    ALTER COLUMN document_category SET NOT NULL,
    ALTER COLUMN document_group SET NOT NULL;
EXCEPTION
    WHEN OTHERS THEN
        GET STACKED DIAGNOSTICS v_pg_exception_detail = PG_EXCEPTION_DETAIL;
        RAISE NOTICE 'Error in amend_documents_columns_not_null: % - %', SQLSTATE, SQLERRM;
        RAISE NOTICE 'Error details: %', v_pg_exception_detail;
        RAISE;
END;
$migration$;
