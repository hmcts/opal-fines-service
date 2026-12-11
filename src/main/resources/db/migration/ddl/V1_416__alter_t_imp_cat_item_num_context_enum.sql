/**
* OPAL Program
*
* MODULE      : alter_t_imp_cat_item_num_context_enum.sql
*
* DESCRIPTION : Extends the t_imp_cat_item_num_context_enum
*               to support additional contexts required for
*               Suspense 5 and Suspense 6 functions.
*
* PARAMETERS  : None
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    --------------------------------------------------------
* * 10/11/2026    T McCallion    1.0         PO-11116 - Create lookup function for Imposition Category - Item Number
* * 02/12/2026    I Chandio      1.1         PO-11202 - Add additional Imposition Category contexts
*
**/

ALTER TYPE t_imp_cat_item_num_context_enum
    ADD VALUE IF NOT EXISTS 'AMOUNT_RECEIVED';

ALTER TYPE t_imp_cat_item_num_context_enum
    ADD VALUE IF NOT EXISTS 'CASH_RECEIPTS';

ALTER TYPE t_imp_cat_item_num_context_enum
    ADD VALUE IF NOT EXISTS 'RECEIPTS_FROM_SUSPENSE';