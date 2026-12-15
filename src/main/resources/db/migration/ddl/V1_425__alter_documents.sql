/**
* OPAL Program
*
* MODULE      : alter_documents
*
* DESCRIPTION : Apply documents table schema changes for PO-11359 / PO-11916.
*               New catalogue columns are added nullable for data population;
*               amend_documents_columns_not_null.sql applies the required NOT NULL constraints afterwards.
*
* VERSION HISTORY:
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 03/12/2026    TT             1.1         PO-11359 / PO-11916 - DDL only
**/

ALTER TABLE documents
    RENAME COLUMN document_template TO template_name;

ALTER TABLE documents
    RENAME COLUMN print_parameters TO document_parameters;

ALTER TABLE documents
    DROP COLUMN document_elements;

ALTER TABLE documents
    ALTER COLUMN template_name TYPE VARCHAR(100),
    ADD COLUMN document_elements t_document_element_enum[],
    ADD COLUMN document_name VARCHAR(100),
    ADD COLUMN document_type t_document_type_enum,
    ADD COLUMN supported_file_types r_supported_file_type_enum[],
    ADD COLUMN document_subject t_document_subject_enum,
    ADD COLUMN document_category t_document_category_enum,
    ADD COLUMN document_group t_document_group_enum,
    ADD COLUMN version_number BIGINT,
    DROP COLUMN header_type,
    DROP COLUMN priority,
    DROP COLUMN signature_source,
    DROP COLUMN recipient;

COMMENT ON COLUMN documents.template_name IS 'The name of the template that will be associated with a document.';
COMMENT ON COLUMN documents.document_parameters IS 'A JSON object containing user-definable document parameters.';
COMMENT ON COLUMN documents.document_elements IS 'Payload objects included in document content.';
COMMENT ON COLUMN documents.document_name IS 'The name of the document.';
COMMENT ON COLUMN documents.document_type IS 'The type of the document.';
COMMENT ON COLUMN documents.supported_file_types IS 'Supported output file types.';
COMMENT ON COLUMN documents.document_subject IS 'The subject of the document (i.e. Debtor or Creditor)';
COMMENT ON COLUMN documents.document_category IS 'The high level grouping a given type of document is associated to.';
COMMENT ON COLUMN documents.document_group IS 'The low level grouping of a document.';
COMMENT ON COLUMN documents.version_number IS 'Used to check that related items have not changed since retrieval and prior to being amended.';

DROP TYPE IF EXISTS t_priority_enum;
DROP TYPE IF EXISTS t_signature_source_enum;
DROP TYPE IF EXISTS t_recipient_enum;
