/**
* OPAL Program
*
* MODULE      : update_document_instances_source.sql
*
* DESCRIPTION : Update data in document_instances.source, depending on associated_record_type
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------------------------
* 01/12/2026    TMc            1.0         PO-11361 - DB - Fines - Alter DOCUMENT_INSTANCES table for O&N Payload and Document Generation
*                                          PO-11919 - DB - Fines - Alter DOCUMENT_INSTANCES table for Docs Download & Reprint
**/

UPDATE document_instances
   SET source = CASE
                    WHEN associated_record_type = 'enforcements' THEN 'MANUAL'::t_di_source_enum
                    ELSE 'NOT_ENFORCEMENT'::t_di_source_enum
                END;