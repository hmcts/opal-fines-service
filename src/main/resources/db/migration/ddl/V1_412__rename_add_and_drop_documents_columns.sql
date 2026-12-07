/**
* OPAL Program
*
* MODULE      : alter_documents
*
* DESCRIPTION : Apply documents table schema changes for PO-11359 / PO-11916.
*               New catalogue columns remain nullable in this migration because
*               legacy records are retained pending client confirmation. NOT NULL
*               enforcement must follow after those records are resolved.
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

DROP TYPE IF EXISTS t_priority_enum;
DROP TYPE IF EXISTS t_signature_source_enum;
DROP TYPE IF EXISTS t_recipient_enum;
