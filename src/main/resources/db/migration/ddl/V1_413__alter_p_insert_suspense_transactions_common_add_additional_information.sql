DROP PROCEDURE public.p_insert_suspense_transactions_common;
CREATE PROCEDURE public.p_insert_suspense_transactions_common(
    IN pi_suspense_item_id public.suspense_transactions.suspense_item_id%TYPE,
    IN pi_posted_date public.suspense_transactions.posted_date%TYPE,
    IN posted_by public.suspense_transactions.posted_by%TYPE,
    IN posted_by_name public.suspense_transactions.posted_by_name%TYPE,
    IN pi_transaction_type public.suspense_transactions.transaction_type%TYPE,
    IN pi_amount public.suspense_transactions.amount%TYPE,
    IN pi_associated_record_type public.suspense_transactions.associated_record_type%TYPE,
    IN pi_associated_record_id public.suspense_transactions.associated_record_id%TYPE,
    IN pi_text public.suspense_transactions.text%TYPE,
    IN pi_reversed public.suspense_transactions.reversed%TYPE,
    OUT po_suspense_transaction_id public.suspense_transactions.suspense_transaction_id%TYPE,
    IN pi_additional_information public.suspense_transactions.additional_information%TYPE DEFAULT NULL
)
LANGUAGE plpgsql
AS $procedure$
/**
 * OPAL Program
 *
 * MODULE      : p_insert_suspense_transactions_common
 *
 * DESCRIPTION : Insert a suspense transaction, including optional additional information,
 *               and return the generated transaction ID.
 *
 * PARAMETERS  : IN  pi_suspense_item_id        - Suspense item receiving the transaction
 *             : IN  pi_posted_date             - Transaction posting timestamp
 *             : IN  posted_by                  - Posting user ID
 *             : IN  posted_by_name             - Posting user name
 *             : IN  pi_transaction_type        - Suspense transaction type
 *             : IN  pi_amount                  - Transaction amount
 *             : IN  pi_associated_record_type  - Type of the associated record
 *             : IN  pi_associated_record_id    - ID of the associated record
 *             : IN  pi_text                    - Transaction text
 *             : IN  pi_reversed                - Reversal or dishonour status
 *             : OUT po_suspense_transaction_id - Generated transaction ID
 *             : IN  pi_additional_information  - JSON to store, defaults to NULL
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Ticket        Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * 21/10/2026  I Chandio     PO-10346      DB - Create p_insert_suspense_transactions_common to insert data into the suspense_transactions table
 * 10/12/2026  C Cho         PO-11500      Store optional additional information on insert
 */
DECLARE
    v_pg_exception_detail TEXT;

BEGIN
    -- Insert the transaction and capture its generated ID.
    INSERT INTO public.suspense_transactions (
        suspense_transaction_id,
        suspense_item_id,
        posted_date,
        posted_by,
        posted_by_name,
        transaction_type,
        amount,
        associated_record_type,
        associated_record_id,
        text,
        reversed,
        additional_information
    ) VALUES (
        NEXTVAL('public.suspense_transaction_id_seq'),
        pi_suspense_item_id,
        pi_posted_date,
        posted_by,
        posted_by_name,
        pi_transaction_type,
        pi_amount,
        pi_associated_record_type,
        pi_associated_record_id,
        pi_text,
        pi_reversed,
        pi_additional_information
    )
    RETURNING suspense_transaction_id
    INTO po_suspense_transaction_id;

EXCEPTION

    WHEN SQLSTATE 'P3901'
      OR SQLSTATE 'P3902'
      OR SQLSTATE 'P3903'
      OR SQLSTATE 'P3904'
      OR SQLSTATE 'P3905'
      OR SQLSTATE 'P3906'
      OR SQLSTATE 'P3907'
    THEN
        RAISE NOTICE
            'Error in p_insert_suspense_transactions_common: % - %',
            SQLSTATE, SQLERRM;
        RAISE;

    WHEN OTHERS THEN

        GET STACKED DIAGNOSTICS
            v_pg_exception_detail = PG_EXCEPTION_DETAIL;

        RAISE NOTICE
            'Error in p_insert_suspense_transactions_common: % - %',
            SQLSTATE, SQLERRM;

        RAISE NOTICE
            'Error details: %',
            v_pg_exception_detail;

        RAISE;

END;
$procedure$;


COMMENT ON PROCEDURE public.p_insert_suspense_transactions_common
    IS 'Insert a suspense transaction into SUSPENSE_TRANSACTIONS and return the generated suspense_transaction_id.';
