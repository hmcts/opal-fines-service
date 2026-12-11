/**
* OPAL Program
*
* MODULE      : add_enums_for_document_instances.sql
*
* DESCRIPTION : Create/Alter ENUMs for document_instances
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------------------------
* 01/12/2026    TMc            1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                          PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
**/

CREATE TYPE t_di_source_enum AS ENUM (
    'AUTO',
    'MANUAL',
    'NOT_ENFORCEMENT'
);

ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'PAYLOAD_GENERATED';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'PAYLOAD_GENERATION_FAILED';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'RENDERING_FAILED';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'READY';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'DOWNLOADED';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'PROCESSING_DOWNLOAD_REQUEST';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'READY_FOR_BULK_PRINT';
ALTER TYPE t_di_status_enum ADD VALUE IF NOT EXISTS 'SENT_TO_BULK_PRINT';


ALTER TYPE t_associated_record_type_enum ADD VALUE IF NOT EXISTS 'payment_terms';