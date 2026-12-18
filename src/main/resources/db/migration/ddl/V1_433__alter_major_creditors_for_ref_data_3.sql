/**
* OPAL Program
*
* MODULE      : alter_major_creditors_for_ref_data_3.sql
*
* DESCRIPTION : Make major_creditor_code mandatory, align address_line_1 column length, 
*               add new address_line_4 & 5 columns and drop redundant columns: contact_name, contact_telephone.
*               Drop dependent view v_major_creditor_account_at_a_glance. It will be recreated in separate script
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    -----------------------------------------------------------------------------
* 17/12/2026    TMc            1.0         PO-11862 - DB - Fines - Alter MAJOR_CREDITORS and related View for Ref Data 3
*
**/

--Drop dependent view
DROP VIEW IF EXISTS v_major_creditor_account_at_a_glance;

ALTER TABLE major_creditors
    ALTER COLUMN major_creditor_code SET NOT NULL,
    ALTER COLUMN address_line_1 TYPE VARCHAR(35),
    ADD COLUMN address_line_4 VARCHAR(35) NULL,
    ADD COLUMN address_line_5 VARCHAR(35) NULL,
    DROP COLUMN IF EXISTS contact_name,
    DROP COLUMN IF EXISTS contact_telephone;

COMMENT ON COLUMN major_creditors.address_line_4 IS 'Major creditor address line 4';
COMMENT ON COLUMN major_creditors.address_line_5 IS 'Major creditor address line 5';
