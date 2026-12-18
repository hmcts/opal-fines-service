/**
* OPAL Program
*
* MODULE      : alter_offences_promote_cjs_code_drop_dependency.sql
*
* DESCRIPTION : Promote OFFENCES.cjs_code to the primary key while retaining offence_id for the backfill.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 17/12/2026    TT             1.0         PO-11865 - DB - Fines - Alter OFFENCES for Ref Data 3
*                                          PO-11876 - DB - Fines - Alter IMPOSITIONS and related SP for Ref Data 3
*
**/

ALTER TABLE impositions
    DROP CONSTRAINT IF EXISTS imp_offence_id_fk;

DROP INDEX IF EXISTS off_cjs_code_idx;

ALTER TABLE offences
    DROP CONSTRAINT IF EXISTS offences_pk,
    ADD CONSTRAINT offences_pk PRIMARY KEY (cjs_code);
