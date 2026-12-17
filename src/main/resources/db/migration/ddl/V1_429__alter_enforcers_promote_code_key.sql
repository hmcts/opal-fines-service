/**
* OPAL Program
*
* MODULE      : alter_enforcers_promote_code_key.sql
*
* DESCRIPTION : Alter enforcers table and promote enforcer_code to the primary key.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11735 - DB - Fines - Alter ENFORCERS for Ref Data 3
*
**/

--Promote enforcers business key to be the primary key and do other alterations
DROP INDEX IF EXISTS efs_business_unit_id_idx;
DROP SEQUENCE IF EXISTS enforcer_id_seq;

ALTER TABLE enforcers
    DROP CONSTRAINT IF EXISTS enforcer_id_pk,
    ADD CONSTRAINT enforcers_pk PRIMARY KEY (enforcer_code),
    ADD COLUMN address_line_4    VARCHAR(35),
    ADD COLUMN address_line_4_cy VARCHAR(35),
    ADD COLUMN address_line_5    VARCHAR(35),
    ADD COLUMN address_line_5_cy VARCHAR(35),
    DROP CONSTRAINT IF EXISTS enf_business_unit_id_fk,
    DROP COLUMN IF EXISTS business_unit_id,
    DROP COLUMN IF EXISTS enforcer_id;

COMMENT ON COLUMN enforcers.enforcer_code IS 'Unique business key of this record';
COMMENT ON COLUMN enforcers.address_line_4 IS 'Enforcer address line 4';
COMMENT ON COLUMN enforcers.address_line_5 IS 'Enforcer address line 4';
COMMENT ON COLUMN enforcers.address_line_4_cy IS 'Enforcer address line 4 in welsh';
COMMENT ON COLUMN enforcers.address_line_5_cy IS 'Enforcer address line 5 in welsh';