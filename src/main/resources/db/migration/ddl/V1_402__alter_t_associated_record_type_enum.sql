/**
* OPAL Program
*
* MODULE      : alter_t_associated_record_type_enum.sql
*
* DESCRIPTION :  Add Control Total associated record type for Allocations
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 02/12/2026    S Akinkugbe      1.0         PO-11496 - Add allocations to t_associated_record_type_enum
*
**/

ALTER TYPE t_associated_record_type_enum
ADD VALUE IF NOT EXISTS 'allocations';