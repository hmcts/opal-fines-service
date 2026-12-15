/**
* OPAL Program
*
* MODULE      : delete_from_enforcers_for_nationalisation.sql
*
* DESCRIPTION : Delete records from enforcers to prepare the table to be a national dataset 
*               and ensure enforcer_code is unique when it is set as the primary key.
*               NOTE: Child tables will use the enforcers_legacy table when their FK column is altered and back filled.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 08/12/2026    TMc            1.0         PO-11735 - DB - Fines - Alter ENFORCERS for Ref Data 3
*
**/

DELETE FROM enforcers
WHERE enforcer_id NOT IN (820000000004, 770000000002, 770000000003, 50000000001, 800000000002, 730000000003, 260000000041, 260000000042, 260000000043,
                          260000000001, 1060000000041, 1060000000045, 1060000000043, 1060000000047, 1060000000049, 650000000001,
                          360000000041, 360000000042, 360000000043, 360000000044, 360000000045, 360000000046);

 --Codes:
 --1, 2, 3, 101, 102, 103, 104, 105 (only 1), 106 (only 1),
 --123 (only 1), 801 (only 1), 802 (only 1), 803 (only 1), 804 (only 1), 805 (only 1), 840 (only 1),
 --901, 902, 903, 904, 905, 906


--Ensure the remaining records all have an uniqie enforcer_code
DO $validation$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM enforcers
        GROUP BY enforcer_code
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate enforcer_code values remain on enforcers after preparing table for national dataset.';
    END IF;
END;
$validation$;