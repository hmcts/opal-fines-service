/**
* OPAL Program
*
* MODULE      : alter_impositions_and_offences_finalise_legacy_keys.sql
*
* DESCRIPTION : Finalise impositions and offences after the CJS code backfill.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 15/12/2026    TT             1.0         PO-10865 - Alter OFFENCES remove legacy identifiers after the CJS code backfill.
*                                          PO-10876 - Alter IMPOSITIONS remove legacy identifiers after the CJS code backfill.
*
**/

DROP INDEX IF EXISTS imp_offence_id_idx;

ALTER TABLE impositions
    DROP COLUMN IF EXISTS offence_id;

ALTER TABLE offences
    ALTER COLUMN offence_title TYPE VARCHAR(120),
    ALTER COLUMN offence_title SET NOT NULL,
    ALTER COLUMN offence_title_cy TYPE VARCHAR(120),
    ALTER COLUMN date_used_from SET NOT NULL,
    DROP COLUMN IF EXISTS business_unit_id,
    DROP COLUMN IF EXISTS offence_id;
