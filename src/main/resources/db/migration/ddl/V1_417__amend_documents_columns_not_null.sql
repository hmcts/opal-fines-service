/**
* OPAL Program
*
* MODULE      : amend_documents_columns_not_null
*
* DESCRIPTION : Enforce NOT NULL on required documents catalogue columns.
*
* VERSION HISTORY:
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 07/12/2026    TT             1.1         PO-11359 / PO-11916 - Enforce required columns
**/

ALTER TABLE documents
    ALTER COLUMN document_name SET NOT NULL,
    ALTER COLUMN document_type SET NOT NULL,
    ALTER COLUMN supported_file_types SET NOT NULL,
    ALTER COLUMN document_subject SET NOT NULL,
    ALTER COLUMN document_category SET NOT NULL,
    ALTER COLUMN document_group SET NOT NULL;
