/**
* OPAL Program
*
* MODULE      : alter_impositions_add_cjs_code.sql
*
* DESCRIPTION : Add the CJS code column, comment, index and foreign key to IMPOSITIONS.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 17/12/2026    TT             1.0         PO-11876 - DB - Fines - Alter IMPOSITIONS and related SP for Ref Data 3
*
**/

ALTER TABLE impositions
    ADD COLUMN cjs_code VARCHAR(10) NULL;

COMMENT ON COLUMN impositions.cjs_code IS 'CJS code of the offence for which this penalty was imposed.';

CREATE INDEX imp_cjs_code_idx
    ON impositions (cjs_code);

ALTER TABLE impositions
    ADD CONSTRAINT imp_cjs_code_fk
        FOREIGN KEY (cjs_code) REFERENCES offences(cjs_code);
