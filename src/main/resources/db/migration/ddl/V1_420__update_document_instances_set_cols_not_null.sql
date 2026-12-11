/**
* OPAL Program
*
* MODULE      : update_document_instances_set_cols_not_null.sql
*
* DESCRIPTION : Update data in document_instances for NOT NULL columns then set them to NOT NULL
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------------------------
* 01/12/2026    TMc            1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                          PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
**/

UPDATE document_instances di
   SET template_name = d.template_name
     , requested_by_name = requested_by
  FROM documents d
 WHERE d.document_id = di.document_id;


ALTER TABLE document_instances
    ALTER COLUMN template_name SET NOT NULL,
    ALTER COLUMN requested_by_name SET NOT NULL;