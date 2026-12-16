/**
* OPAL Program
*
* MODULE      : alter_warrant_register_enforcer_code_and_backfill.sql
*
* DESCRIPTION : Replace the enforcer ID with the enforcer code on the warrant register.
*               NOTE: New enforcer_code column is backfilled using the enforcers_legacy table.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11861 - DB - Fines - Alter WARRANT_REGISTER for Ref Data 3
*
**/

ALTER TABLE warrant_register
    ADD COLUMN enforcer_code SMALLINT;

ALTER TABLE warrant_register
    ADD CONSTRAINT wr_enforcer_code_fk
        FOREIGN KEY (enforcer_code) REFERENCES enforcers(enforcer_code);

CREATE INDEX wr_enforcer_code_idx
    ON warrant_register (enforcer_code);


--Backfill new enforcer_code column using the enforcers_legacy table.
UPDATE warrant_register wr
   SET enforcer_code = e.enforcer_code
  FROM enforcers_legacy e
 WHERE wr.enforcer_id = e.enforcer_id;


DROP INDEX IF EXISTS wr_enforcer_id_idx;

ALTER TABLE warrant_register
    ALTER COLUMN enforcer_code SET NOT NULL,
    DROP COLUMN IF EXISTS enforcer_id;

COMMENT ON COLUMN warrant_register.enforcer_code IS 'Code of the enforcer this warrant is allocated to';