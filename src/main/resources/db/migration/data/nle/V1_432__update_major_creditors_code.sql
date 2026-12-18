/**
* OPAL Program
*
* MODULE      : update_major_creditors_code.sql
*
* DESCRIPTION : Update major_creditors.major_creditor_code where it contains a NULL value.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    -----------------------------------------------------------------------------
* 17/12/2026    TMc            1.0         PO-11862 - DB - Fines - Alter MAJOR_CREDITORS and related View for Ref Data 3
*
**/

UPDATE major_creditors 
   SET major_creditor_code = 'T' || business_unit_id
 WHERE major_creditor_code IS NULL;