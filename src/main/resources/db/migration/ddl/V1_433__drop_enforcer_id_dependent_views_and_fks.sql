/**
* OPAL Program
*
* MODULE      : drop_enforcer_id_dependent_views.sql
*
* DESCRIPTION : Drop schema-bound enforcer ID views before migrating their source tables.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    --------------------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11735 - DB - Fines - Alter ENFORCERS for Ref Data 3
*                                          PO-11849 - DB - Fines - Alter DEFENDANT_ACCOUNTS and related Views, SPs for Ref Data 3
*                                          PO-11856 - DB - Fines - Alter ENFORCEMENTS and related SP for Ref Data 3
*                                          PO-11860 - DB - Fines - Alter ENFORCER_ALLOCATIONS for Ref Data 3
*                                          PO-11861 - DB - Fines - Alter WARRANT_REGISTER for Ref Data 3 
**/

DROP VIEW IF EXISTS v_audit_defendant_accounts;
DROP VIEW IF EXISTS v_defendant_accounts_summary;
DROP VIEW IF EXISTS v_enforcement_status;


--Drop FK's from enforcers child tables
ALTER TABLE defendant_accounts
    DROP CONSTRAINT IF EXISTS da_enf_override_enforcer_id_fk;

ALTER TABLE enforcements
    DROP CONSTRAINT IF EXISTS enf_enforcer_id_fk;

ALTER TABLE enforcer_allocations
    DROP CONSTRAINT IF EXISTS ea_enforcer_id_fk;

ALTER TABLE warrant_register
    DROP CONSTRAINT IF EXISTS wr_enforcer_id_fk;