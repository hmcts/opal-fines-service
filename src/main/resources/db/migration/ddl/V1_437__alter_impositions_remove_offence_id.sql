/**
* OPAL Program
*
* MODULE      : alter_impositions_remove_offence_id.sql
*
* DESCRIPTION : Remove the impositions offence index and offence_id after the NLE CJS code backfill.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 17/12/2026    TT             1.0         PO-11876 - DB - Fines - Alter IMPOSITIONS and related SP for Ref Data 3
*
**/

DROP INDEX IF EXISTS imp_offence_id_idx;

ALTER TABLE impositions
    DROP COLUMN IF EXISTS offence_id;
