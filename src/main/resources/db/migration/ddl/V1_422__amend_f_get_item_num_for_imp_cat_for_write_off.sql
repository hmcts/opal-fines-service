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
 * DESCRIPTION : Look up an item number for an imposition category and context.
 *               Register new contexts in t_imp_cat_item_num_context_enum before using them here.
 *
 * PARAMETERS  : IN pi_imposition_category - Imposition category to map.
 *             : IN pi_context             - Context that selects the item number mapping.
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Ticket      Nature of Change
 * ----------  ------------  ----------  --------------------------------------------------
 * 10/11/2026  T McCallion    PO-11116    Create lookup function for Imposition Category - Item Number
 * 02/12/2026  I Chandio      PO-11202    Extend lookup function for additional Suspense contexts
 * 14/12/2026  P Brumby       PO-12498    Add control total item numbers for WRITE_OFF
 */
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

        WHEN 'WRITE_OFF' THEN
            CASE pi_imposition_category
                WHEN 'Compensation'                    THEN v_item_number := 230;
                WHEN 'Costs'                           THEN v_item_number := 229;
                WHEN 'Court Charge'                    THEN v_item_number := 807;
                WHEN 'Crown Prosecution Costs'         THEN v_item_number := 303;
                WHEN 'Fines'                           THEN v_item_number := 224;
                WHEN 'Legal Aid'                       THEN v_item_number := 225;
                WHEN 'Victim Surcharge'                THEN v_item_number := 407;
                WHEN 'Witness Expenses & Central Fund' THEN v_item_number := 228;
                ELSE
                    --Do Nothing
            END CASE;

        ELSE
            --Do Nothing

    END CASE;

    RETURN v_item_number;
END;
$BODY$;
