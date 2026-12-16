/**
* OPAL Program
*
* MODULE      : alter_defendant_accounts_enf_override_enforcer_code_and_backfill.sql
*
* DESCRIPTION : Replace the override enforcer ID with the enforcer code on defendant accounts.
*               NOTE: New enf_override_enforcer_code column is backfilled using the enforcers_legacy table.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    --------------------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11849 - DB - Fines - Alter DEFENDANT_ACCOUNTS and related Views, SPs for Ref Data 3
*
**/

ALTER TABLE defendant_accounts
    ADD COLUMN enf_override_enforcer_code SMALLINT;

ALTER TABLE defendant_accounts
    ADD CONSTRAINT da_enf_override_enforcer_code_fk
        FOREIGN KEY (enf_override_enforcer_code) REFERENCES enforcers(enforcer_code);

CREATE INDEX da_enf_override_enforcer_code_idx
    ON defendant_accounts (enf_override_enforcer_code);


--Backfill new enf_override_enforcer_code column using the enforcers_legacy table.
UPDATE defendant_accounts da
   SET enf_override_enforcer_code = e.enforcer_code
  FROM enforcers_legacy e
 WHERE da.enf_override_enforcer_id = e.enforcer_id;

 
DROP INDEX IF EXISTS da_enf_override_enforcer_id_idx;

ALTER TABLE defendant_accounts
    DROP COLUMN IF EXISTS enf_override_enforcer_id;

COMMENT ON COLUMN defendant_accounts.enf_override_enforcer_code IS 'The enforcer that will be allocated to enforcement override result';