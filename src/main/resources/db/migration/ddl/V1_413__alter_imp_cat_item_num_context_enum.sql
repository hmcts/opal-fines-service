/**
* CGI OPAL Program
*
* MODULE      : alter_imp_cat_item_num_context_enum.sql
*
* DESCRIPTION : Add the Admin Write Off context to the imposition category item number enum.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ---------------------------------------------
* 09/12/2026    P Brumby       1.0         PO-12496 - Add WRITE_OFF to t_imp_cat_item_num_context_enum.
*
**/

ALTER TYPE t_imp_cat_item_num_context_enum
    ADD VALUE IF NOT EXISTS 'WRITE_OFF';
