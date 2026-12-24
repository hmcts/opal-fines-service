/**
* OPAL Program
*
* MODULE      : alter_enforcer_allocations_enforcer_code_and_backfill.sql
*
* DESCRIPTION : Replace the enforcer ID with the enforcer code on enforcer allocations.
*               NOTE: New enforcer_code column is backfilled using the enforcers_legacy table.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11860 - DB - Fines - Alter ENFORCER_ALLOCATIONS for Ref Data 3
*
**/

ALTER TABLE enforcer_allocations
    ADD COLUMN enforcer_code SMALLINT;

ALTER TABLE enforcer_allocations
    ADD CONSTRAINT ea_enforcer_code_fk
        FOREIGN KEY (enforcer_code) REFERENCES enforcers(enforcer_code);

CREATE INDEX ea_enforcer_code_idx
    ON enforcer_allocations (enforcer_code);


--Backfill new enforcer_code column using the enforcers_legacy table.
UPDATE enforcer_allocations ea
   SET enforcer_code = e.enforcer_code
  FROM enforcers_legacy e
 WHERE ea.enforcer_id = e.enforcer_id;

 
DROP INDEX IF EXISTS ea_allocations_enforcer_id_idx;

ALTER TABLE enforcer_allocations
    ALTER COLUMN enforcer_code SET NOT NULL,
    DROP COLUMN IF EXISTS enforcer_id;

COMMENT ON COLUMN enforcer_allocations.enforcer_code IS 'Code of the enforcer this allocation is for';