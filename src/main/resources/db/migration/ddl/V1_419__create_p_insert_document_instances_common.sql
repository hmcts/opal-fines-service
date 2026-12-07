CREATE OR REPLACE PROCEDURE p_insert_document_instances_common(
    IN pi_document_id                 document_instances.document_id%TYPE,
    IN pi_business_unit_id            document_instances.business_unit_id%TYPE,
    IN pi_requested_by                document_instances.requested_by%TYPE,
    IN pi_requested_by_name           document_instances.requested_by_name%TYPE,
    IN pi_requested_at                document_instances.requested_at%TYPE,
    IN pi_associated_record_type      document_instances.associated_record_type%TYPE,
    IN pi_associated_record_id        document_instances.associated_record_id%TYPE,
    IN pi_document_parameters_values  document_instances.document_parameters_values%TYPE,
    IN pi_source                      document_instances.source%TYPE,
    IN pi_status                      document_instances.status%TYPE,
    OUT po_document_instance_id       document_instances.document_instance_id%TYPE
)
LANGUAGE plpgsql
AS $BODY$
/**
* OPAL Program
*
* MODULE      : p_insert_document_instances_common
*
* DESCRIPTION : Insert a Document Instance record, deriving the template_name.
*               The following columns will be populated by the back-end during document instance processing:
*                   location_uuid, generated_at, downloaded_by, downloaded_by_name, downloaded_at, pdpl_json, document_subject_account_id, batch_number
*
* PARAMETERS  : pi_document_id                - ID of the document this document instance is for.
*               pi_business_unit_id           - ID of the business unit this document instance is for.
*               pi_requested_by               - ID of the business unit user that requested this document instance.
*               pi_requested_by_name          - Name of the business unit user that requested this document instance.
*               pi_requested_at               - Request timestamp
*               pi_associated_record_type     - Type of record identified by associated_record_id.
*               pi_associated_record_id       - ID of the associated record.
*               pi_document_parameters_values - JSON object containing the name/value pairs for the parameters the user has defined for the document.
*               pi_source                     - Whether created by Manual/Auto Enforcement or not related to Enforcement.
*               pi_status                     - Initial Document Instance status, usually 'New'
*               po_document_instance_id       - Newly created Document Instance identifier
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ----------------------------------------------------------------------------------------------
* 03/12/2026    TMc         1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                       PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
*
**/
DECLARE
    v_pg_exception_detail   TEXT;
    v_template_name         documents.template_name%TYPE;
BEGIN
    SELECT template_name
      INTO STRICT v_template_name
      FROM documents
     WHERE document_id = pi_document_id;

    INSERT INTO document_instances (
          document_instance_id
        , document_id
        , business_unit_id
        , requested_by
        , requested_by_name
        , requested_at
        , associated_record_type
        , associated_record_id
        , status
        , document_parameters_values
        , source
        , template_name
        , location_uuid
        , generated_at
        , downloaded_by
        , downloaded_by_name
        , downloaded_at
        , pdpl_json
        , document_subject_account_id
        , batch_number
    )
    VALUES (
          nextval('document_instance_id_seq')
        , pi_document_id
        , pi_business_unit_id
        , pi_requested_by
        , pi_requested_by_name
        , pi_requested_at
        , pi_associated_record_type
        , pi_associated_record_id
        , pi_status
        , pi_document_parameters_values
        , pi_di_source
        , v_template_name
        , NULL
        , NULL
        , NULL
        , NULL
        , NULL
        , NULL
        , NULL
        , NULL
    )
    RETURNING document_instance_id
         INTO po_document_instance_id;

EXCEPTION
    WHEN OTHERS THEN
        
        GET STACKED DIAGNOSTICS v_pg_exception_detail = PG_EXCEPTION_DETAIL;
        RAISE NOTICE 'Error in p_insert_document_instances_common: % - %', SQLSTATE, SQLERRM;
        RAISE NOTICE 'Error details: %', v_pg_exception_detail;

        RAISE EXCEPTION 'Error in p_insert_document_instances_common: % - %', SQLSTATE, SQLERRM 
            USING DETAIL = v_pg_exception_detail;
END;
$BODY$;

COMMENT ON PROCEDURE p_insert_document_instances_common
    IS 'Insert a record into DOCUMENT_INSTANCES, looking up template_name from documents, and return the generated document_instance_id.';
