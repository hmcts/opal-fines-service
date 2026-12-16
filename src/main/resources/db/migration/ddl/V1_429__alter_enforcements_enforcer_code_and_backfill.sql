/**
* OPAL Program
*
* MODULE      : alter_enforcements_enforcer_code_and_backfill.sql
*
* DESCRIPTION : Replace the enforcer ID with the enforcer code on enforcements.
*               NOTE: New enforcer_code column is backfilled using the enforcers_legacy table.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11856 - DB - Fines - Alter ENFORCEMENTS and related SP for Ref Data 3
*
**/

ALTER TABLE enforcements
    ADD COLUMN enforcer_code SMALLINT;

ALTER TABLE enforcements
    ADD CONSTRAINT enf_enforcer_code_fk
        FOREIGN KEY (enforcer_code) REFERENCES enforcers(enforcer_code);

CREATE INDEX enf_enforcer_code_idx
    ON enforcements (enforcer_code);


--Backfill new enforcer_code column using the enforcers_legacy table.
UPDATE enforcements enf
   SET enforcer_code = e.enforcer_code
  FROM enforcers_legacy e
 WHERE enf.enforcer_id = e.enforcer_id;


DROP INDEX IF EXISTS enf_enforcer_id_idx;

ALTER TABLE enforcements
    DROP COLUMN IF EXISTS enforcer_id;

COMMENT ON COLUMN enforcements.enforcer_code IS 'The enforcer/process server for this enforcement action';