/**
* OPAL Program
*
* MODULE      : alter_impositions_and_offences_promote_cjs_code.sql
*
* DESCRIPTION : Alter OFFENCES and IMPOSITIONS for Ref Data 3
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 15/12/2026    TT             1.0         PO-10865 - Alter OFFENCES use cjs_code for Ref Data 3.
*                                          PO-10876 - Alter IMPOSITIONS use cjs_code for Ref Data 3.
*
**/

ALTER TABLE impositions
    DROP CONSTRAINT IF EXISTS imp_offence_id_fk;

ALTER TABLE offences
    DROP CONSTRAINT IF EXISTS offences_pk,
    ADD CONSTRAINT offences_pk PRIMARY KEY (cjs_code);

ALTER TABLE impositions
    ADD COLUMN cjs_code VARCHAR(10) NULL;

COMMENT ON COLUMN impositions.cjs_code IS 'Offence CJS code.';

ALTER TABLE impositions
    ADD CONSTRAINT imp_cjs_code_fk
        FOREIGN KEY (cjs_code) REFERENCES offences(cjs_code);

CREATE INDEX imp_cjs_code_idx
    ON impositions (cjs_code);
