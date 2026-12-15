/**
* OPAL Program
*
* MODULE      : migrate_impositions_cjs_code.sql
*
* DESCRIPTION : Backfill impositions with the national offence CJS code.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 15/12/2026    TT             1.0         PO-10876 - Alter IMPOSITIONS and related SP for Ref Data 3.
*
**/

UPDATE impositions i
   SET cjs_code = o.cjs_code,
       offence_code = NULL,
       offence_title = NULL
  FROM offences o
 WHERE i.offence_id = o.offence_id
   AND i.offence_id IS NOT NULL;
