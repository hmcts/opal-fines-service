/**
* OPAL Program
*
* MODULE      : migrate_impositions_cjs_code.sql
*
* DESCRIPTION : Backfill IMPOSITIONS with the national offence CJS code for NLE.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 17/12/2026    TT             1.0         PO-11876 - DB - Fines - Alter IMPOSITIONS and related SP for Ref Data 3
*
**/

UPDATE impositions i
   SET cjs_code = o.cjs_code,
       offence_code = NULL,
       offence_title = NULL
  FROM offences o
 WHERE i.offence_id = o.offence_id;
