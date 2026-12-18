/**
* OPAL Program
*
* MODULE      : alter_offences_columns_and_remove_offence_id.sql
*
* DESCRIPTION : Apply the remaining OFFENCES column changes and remove its offence_id column.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 17/12/2026    TT             1.0         PO-11865 - DB - Fines - Alter OFFENCES for Ref Data 3
*
**/

ALTER TABLE offences
    ALTER COLUMN offence_title TYPE VARCHAR(120),
    ALTER COLUMN offence_title SET NOT NULL,
    ALTER COLUMN offence_title_cy TYPE VARCHAR(120),
    ALTER COLUMN date_used_from SET NOT NULL,
    DROP COLUMN IF EXISTS business_unit_id,
    DROP COLUMN IF EXISTS offence_id;
