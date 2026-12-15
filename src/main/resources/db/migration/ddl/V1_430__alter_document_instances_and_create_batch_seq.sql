/**
* OPAL Program
*
* MODULE      : alter_document_instances_and_create_batch_seq.sql
*
* DESCRIPTION : Alter document_instances table
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------------------------
* 01/12/2026    TMc            1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                          PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
**/

DROP INDEX IF EXISTS di_bu_document_status_date_idx;

ALTER TABLE document_instances RENAME COLUMN generated_by   TO requested_by;
ALTER TABLE document_instances RENAME COLUMN generated_date TO requested_at;
ALTER TABLE document_instances RENAME COLUMN printed_date   TO downloaded_at;

ALTER TABLE document_instances
    ALTER COLUMN document_id TYPE VARCHAR(12),
    ADD COLUMN template_name VARCHAR(100),           --Needs setting to NOT NULL - update_document_instances_set_cols_not_null.sql
    ADD COLUMN location_uuid UUID,
    ADD COLUMN document_parameters_values JSON,
    ADD COLUMN requested_by_name VARCHAR(100),       --Needs setting to NOT NULL - update_document_instances_set_cols_not_null.sql
    ADD COLUMN generated_at TIMESTAMP,
    ADD COLUMN downloaded_by VARCHAR(20),
    ADD COLUMN downloaded_by_name VARCHAR(100),
    ADD COLUMN pdpl_json JSON,
    ADD COLUMN document_subject_account_id BIGINT,
    ADD COLUMN batch_number BIGINT,
    ADD COLUMN source t_di_source_enum NOT NULL DEFAULT 'NOT_ENFORCEMENT',
    DROP COLUMN IF EXISTS document_content;


COMMENT ON COLUMN document_instances.requested_by IS 'ID of the user that requested the document instance.';
COMMENT ON COLUMN document_instances.requested_at IS 'The Date and Time the document instance was requested.';
COMMENT ON COLUMN document_instances.downloaded_at IS 'The Date and Time the generated document was first downloaded.';
COMMENT ON COLUMN document_instances.template_name IS 'The document template at the point-in-time the document instance was created.';
COMMENT ON COLUMN document_instances.location_uuid IS 'The Azure unique identifier of the stored document instance payload (JSON) file.';
COMMENT ON COLUMN document_instances.document_parameters_values IS 'JSON object containing the name/value pairs for the parameters the user has defined for the document.';
COMMENT ON COLUMN document_instances.requested_by_name IS 'The name of the user who requested the document instance.';
COMMENT ON COLUMN document_instances.generated_at IS 'The Date and Time the document instance was generated.';
COMMENT ON COLUMN document_instances.downloaded_by IS 'ID of the user who downloaded the generated document first.';
COMMENT ON COLUMN document_instances.downloaded_by_name IS 'The name of the user who downloaded the generated document first.';
COMMENT ON COLUMN document_instances.pdpl_json IS 'JSON containing information related to the document payload to be used for PDPL logging.';
COMMENT ON COLUMN document_instances.document_subject_account_id IS 'The defendant_account_id or creditor_account_id, depending on the value of documents.document_subject for the related document.';
COMMENT ON COLUMN document_instances.batch_number IS 'The batch number for all the document instances that have been selected to merge.';
COMMENT ON COLUMN document_instances.source IS 'Whether created by Manual/Auto Enforcement or not related to Enforcement.';
COMMENT ON COLUMN document_instances.business_unit_id IS 'ID of the business unit this document instance was generated for';


CREATE INDEX di_bu_document_status_date_idx
    ON document_instances (business_unit_id, document_id, status, generated_at);


ALTER TABLE document_instances
    DROP CONSTRAINT IF EXISTS di_ass_record_type_cc;

ALTER TABLE document_instances                      --TODO Check data in NLE environments
    ADD CONSTRAINT di_ass_record_type_cc
    CHECK (associated_record_type::text IN (
        'defendant_accounts',
        'enforcements',
        'impositions',
        'payment_terms'
    ));


CREATE SEQUENCE di_batch_num_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    NO CYCLE
    CACHE 1;

ALTER SEQUENCE di_batch_num_seq OWNED BY document_instances.batch_number;
