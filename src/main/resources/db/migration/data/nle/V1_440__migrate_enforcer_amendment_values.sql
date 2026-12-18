/**
* OPAL Program
*
* MODULE      : migrate_enforcer_amendment_values.sql
*
* DESCRIPTION : Replace audited enforcer IDs with their enforcer codes using the enforcers_legacy table.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11735 - DB - Fines - Alter ENFORCERS for Ref Data 3
*
**/

UPDATE amendments a
   SET old_value = e.enforcer_code::TEXT
  FROM enforcers_legacy e
 WHERE a.field_code = 14
   AND a.old_value = e.enforcer_id::TEXT;

UPDATE amendments a
   SET new_value = e.enforcer_code::TEXT
  FROM enforcers_legacy e
 WHERE a.field_code = 14
   AND a.new_value = e.enforcer_id::TEXT;
