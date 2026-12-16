CREATE OR REPLACE FUNCTION f_get_item_num_for_imp_cat(
    pi_imposition_category t_imposition_category_enum,
    pi_context t_imp_cat_item_num_context_enum
)
RETURNS control_totals.item_number%TYPE
LANGUAGE plpgsql
IMMUTABLE
PARALLEL SAFE
AS $BODY$
/**
* OPAL Program
*
* MODULE      : f_get_item_num_for_imp_cat
*
* DESCRIPTION : Function to lookup an Item Number for a given
*               Imposition Category, depending on the context.
*
*               NOTE: When amending this function and adding
*                     a new value to the case statement,
*                     ensure the new value has been added to
*                     t_imp_cat_item_num_context_enum.
*
* PARAMETERS  :
*
* pi_imposition_category : Imposition Category for which the
*                          Item Number is required.
*
* pi_context             : Context used to determine the
*                          appropriate Item Number mapping.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    -----------------------------------------------------------------------
* 10/11/2026    T McCallion    1.0         PO-11116 - Create lookup function for Imposition Category - Item Number
* 02/12/2026    I Chandio      1.1         PO-11202 - Extend lookup function for additional Suspense contexts
*
**/
DECLARE
    v_item_number control_totals.item_number%TYPE;

BEGIN
    CASE pi_context

        WHEN 'MAC' THEN
            CASE pi_imposition_category
                WHEN 'Compensation'                    THEN v_item_number := 214;
                WHEN 'Costs'                           THEN v_item_number := 213;
                WHEN 'Court Charge'                    THEN v_item_number := 805;
                WHEN 'Crown Prosecution Costs'         THEN v_item_number := 301;
                WHEN 'Fines'                           THEN v_item_number := 208;
                WHEN 'Legal Aid'                       THEN v_item_number := 209;
                WHEN 'Victim Surcharge'                THEN v_item_number := 405;
                WHEN 'Witness Expenses & Central Fund' THEN v_item_number := 212;
                ELSE
                    --Do Nothing
            END CASE;

        WHEN 'AMOUNT_RECEIVED' THEN
            CASE pi_imposition_category
                WHEN 'Compensation'                    THEN v_item_number := 222;
                WHEN 'Costs'                           THEN v_item_number := 221;
                WHEN 'Court Charge'                    THEN v_item_number := 806;
                WHEN 'Crown Prosecution Costs'         THEN v_item_number := 302;
                WHEN 'Fines'                           THEN v_item_number := 216;
                WHEN 'Legal Aid'                       THEN v_item_number := 217;
                WHEN 'Victim Surcharge'                THEN v_item_number := 406;
                WHEN 'Witness Expenses & Central Fund' THEN v_item_number := 220;
                ELSE
                    --Do Nothing
            END CASE;

        WHEN 'CASH_RECEIPTS' THEN
            CASE pi_imposition_category
                WHEN 'Compensation'                    THEN v_item_number := 7;
                WHEN 'Costs'                           THEN v_item_number := 6;
                WHEN 'Court Charge'                    THEN v_item_number := 800;
                WHEN 'Crown Prosecution Costs'         THEN v_item_number := 40;
                WHEN 'Fines'                           THEN v_item_number := 1;
                WHEN 'Legal Aid'                       THEN v_item_number := 2;
                WHEN 'Victim Surcharge'                THEN v_item_number := 400;
                WHEN 'Witness Expenses & Central Fund' THEN v_item_number := 5;
                ELSE
                    --Do Nothing
            END CASE;

        WHEN 'RECEIPTS_FROM_SUSPENSE' THEN
            CASE pi_imposition_category
                WHEN 'Compensation'                    THEN v_item_number := 15;
                WHEN 'Costs'                           THEN v_item_number := 14;
                WHEN 'Court Charge'                    THEN v_item_number := 801;
                WHEN 'Crown Prosecution Costs'         THEN v_item_number := 41;
                WHEN 'Fines'                           THEN v_item_number := 9;
                WHEN 'Legal Aid'                       THEN v_item_number := 10;
                WHEN 'Victim Surcharge'                THEN v_item_number := 401;
                WHEN 'Witness Expenses & Central Fund' THEN v_item_number := 13;
                ELSE
                    --Do Nothing
            END CASE;

        ELSE
            --Do Nothing

    END CASE;

    RETURN v_item_number;
END;
$BODY$;