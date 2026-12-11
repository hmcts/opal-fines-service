CREATE PROCEDURE p_create_allocation(
    IN imposition_id            impositions.imposition_id%TYPE,
    IN defendant_transaction_id defendant_transactions.defendant_transaction_id%TYPE,
    IN write_off_amount         defendant_accounts.amount_imposed%TYPE
)
LANGUAGE plpgsql
AS $procedure$
/**
 * CGI OPAL Program
 *
 * MODULE      : p_create_allocation
 *
 * DESCRIPTION : Link one write-off allocation to an imposition and posted defendant transaction.
 *
 * PARAMETERS  : IN imposition_id            - Imposition receiving the write-off allocation
 *             : IN defendant_transaction_id - Posted write-off transaction supplying the timestamp
 *             : IN write_off_amount         - Positive whole-pence allocation amount
 *
 * VERSION HISTORY:
 *
 * Date        Author        Version       Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * 10/12/2026  P Brumby      1.0           PO-12501 Create the write-off allocation procedure
 */
DECLARE
    pi_imposition_id              ALIAS FOR $1;
    pi_defendant_transaction_id   ALIAS FOR $2;
    pi_write_off_amount           ALIAS FOR $3;
    c_routine_name                CONSTANT TEXT := 'p_create_allocation';
    c_max_allocation_amount       CONSTANT NUMERIC := 9999999999999999.99;
    c_missing_transaction_message CONSTANT TEXT :=
        'defendant transaction not found for the supplied defendant_transaction_id';
    c_missing_imposition_message  CONSTANT TEXT := 'imposition not found for the supplied imposition_id';
    v_posted_date                defendant_transactions.posted_date%TYPE;
    v_transaction_account_id     defendant_transactions.defendant_account_id%TYPE;
    v_transaction_type           defendant_transactions.transaction_type%TYPE;
    v_imposition_account_id      impositions.defendant_account_id%TYPE;
    v_constraint_name            TEXT;

BEGIN
    IF pi_imposition_id IS NULL THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4202',
            MESSAGE = FORMAT('%s: imposition_id is required', c_routine_name);
    END IF;

    IF pi_defendant_transaction_id IS NULL THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4203',
            MESSAGE = FORMAT('%s: defendant_transaction_id is required', c_routine_name);
    END IF;

    IF pi_write_off_amount IS NULL THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4204',
            MESSAGE = FORMAT('%s: write_off_amount is required', c_routine_name);
    END IF;

    IF pi_write_off_amount <= 0
       OR pi_write_off_amount > c_max_allocation_amount
       OR pi_write_off_amount <> ROUND(pi_write_off_amount, 2) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4205',
            MESSAGE = FORMAT('%s: write_off_amount must be positive and exactly representable as numeric(18,2)',
                             c_routine_name);
    END IF;

    SELECT posted_date, defendant_account_id, transaction_type
      INTO v_posted_date, v_transaction_account_id, v_transaction_type
      FROM defendant_transactions dt
     WHERE dt.defendant_transaction_id = pi_defendant_transaction_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4201',
            MESSAGE = FORMAT('%s: %s', c_routine_name, c_missing_transaction_message);
    END IF;

    SELECT defendant_account_id
      INTO v_imposition_account_id
      FROM impositions imp
     WHERE imp.imposition_id = pi_imposition_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4206',
            MESSAGE = FORMAT('%s: %s', c_routine_name, c_missing_imposition_message);
    END IF;

    IF v_transaction_account_id <> v_imposition_account_id THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4207',
            MESSAGE = FORMAT('%s: imposition and defendant transaction must belong to the same defendant account',
                             c_routine_name);
    END IF;

    IF v_transaction_type IS DISTINCT FROM 'WRTOFF' THEN
        RAISE EXCEPTION USING
            ERRCODE = 'P4208',
            MESSAGE = FORMAT('%s: linked defendant transaction must have transaction type WRTOFF', c_routine_name);
    END IF;

    BEGIN
        INSERT INTO allocations (
              allocation_id
            , imposition_id
            , allocated_date
            , allocated_amount
            , transaction_type
            , allocation_function
            , defendant_transaction_id
        )
        VALUES (
              NEXTVAL('allocation_id_seq')
            , pi_imposition_id
            , v_posted_date
            , pi_write_off_amount
            , 'WRTOFF'
            , 'p_write_off_imposition'
            , pi_defendant_transaction_id
        );
    EXCEPTION
        WHEN FOREIGN_KEY_VIOLATION OR UNIQUE_VIOLATION THEN
            GET STACKED DIAGNOSTICS v_constraint_name = CONSTRAINT_NAME;

            CASE v_constraint_name
                WHEN 'all_defendant_transaction_id_fk' THEN
                    RAISE EXCEPTION USING
                        ERRCODE = 'P4201',
                        MESSAGE = FORMAT('%s: %s', c_routine_name, c_missing_transaction_message);
                WHEN 'all_imposition_id_fk' THEN
                    RAISE EXCEPTION USING
                        ERRCODE = 'P4206',
                        MESSAGE = FORMAT('%s: %s', c_routine_name, c_missing_imposition_message);
                WHEN 'allocations_pk' THEN
                    RAISE EXCEPTION USING
                        ERRCODE = '23505',
                        MESSAGE = FORMAT('%s: allocation could not be persisted', c_routine_name);
                ELSE
                    RAISE;
            END CASE;
    END;

EXCEPTION
    WHEN OTHERS THEN
        RAISE;
END;
$procedure$;

COMMENT ON PROCEDURE p_create_allocation
(
    BIGINT,
    BIGINT,
    NUMERIC(18,2)
)
IS 'Insert an imposition allocation entry into ALLOCATIONS for Write-off.';
