CREATE OR REPLACE PROCEDURE p_create_defendant_transaction(
    IN  pi_defendant_account_id       defendant_accounts.defendant_account_id%TYPE,
    IN  pi_imposition_id              impositions.imposition_id%TYPE,
    IN  pi_write_off_amount           defendant_accounts.amount_imposed%TYPE,
    IN  pi_write_off_code_id          write_off_codes.write_off_code_id%TYPE,
    IN  pi_write_off_reason_details   defendant_transactions.text%TYPE,
    IN  pi_posted_by                  defendant_transactions.posted_by%TYPE,
    IN  pi_posted_by_name             defendant_transactions.posted_by_name%TYPE,
    OUT po_defendant_transaction_id   defendant_transactions.defendant_transaction_id%TYPE
)
LANGUAGE plpgsql
AS $procedure$
/**
* CGI OPAL Program
*
* MODULE      : create_p_create_defendant_transaction.sql
*
* DESCRIPTION : Record a write-off transaction for one defendant imposition.
*
* PARAMETERS  : pi_defendant_account_id      - Defendant account receiving the write-off
*               pi_imposition_id             - Imposition belonging to the supplied defendant account
*               pi_write_off_amount          - Positive write-off amount in whole pence
*               pi_write_off_code_id         - Selected write-off reason identifier
*               pi_write_off_reason_details  - Complete write-off reason details
*               pi_posted_by                 - Authenticated posting user identifier
*               pi_posted_by_name            - Posting user display name at the time of the write-off
*               po_defendant_transaction_id  - OUT identifier of the inserted transaction
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 14/12/2026    P Brumby       1.0         PO-12500 - Create p_create_defendant_transaction
*
**/
DECLARE
    c_max_amount CONSTANT NUMERIC := 9999999999999999.99;
BEGIN
    IF pi_defendant_account_id IS NULL OR pi_imposition_id IS NULL OR pi_write_off_amount IS NULL
        OR NULLIF(BTRIM(pi_write_off_code_id), '') IS NULL
        OR NULLIF(BTRIM(pi_write_off_reason_details), '') IS NULL
        OR NULLIF(BTRIM(pi_posted_by), '') IS NULL
        OR NULLIF(BTRIM(pi_posted_by_name), '') IS NULL THEN
        RAISE EXCEPTION 'p_create_defendant_transaction: required write-off input is missing'
            USING ERRCODE = 'P5101';
    END IF;

    IF pi_write_off_amount <= 0 OR pi_write_off_amount > c_max_amount
        OR pi_write_off_amount <> TRUNC(pi_write_off_amount, 2) THEN
        RAISE EXCEPTION 'p_create_defendant_transaction: write-off amount must be positive and fit in whole pence'
            USING ERRCODE = 'P5102';
    END IF;

    IF NOT (pi_write_off_code_id = ANY (ENUM_RANGE(NULL::t_write_off_code_enum)::TEXT[])) THEN
        RAISE EXCEPTION 'p_create_defendant_transaction: write-off reason cannot be stored'
            USING ERRCODE = 'P5104';
    END IF;

    -- Verify the pairing in the insert statement so an unmatched imposition uses no sequence ID.
    INSERT INTO defendant_transactions AS dt (
        defendant_transaction_id,
        defendant_account_id,
        associated_record_type,
        associated_record_id,
        transaction_type,
        transaction_amount,
        write_off_code,
        text,
        posted_by,
        posted_by_name,
        posted_date
    )
    SELECT
        NEXTVAL('defendant_transaction_id_seq'),
        i.defendant_account_id,
        'impositions',
        i.imposition_id::TEXT,
        'WRTOFF',
        pi_write_off_amount,
        pi_write_off_code_id::t_write_off_code_enum,
        pi_write_off_reason_details,
        pi_posted_by,
        pi_posted_by_name,
        CLOCK_TIMESTAMP()::TIMESTAMP
    FROM impositions AS i
    WHERE i.imposition_id = pi_imposition_id
      AND i.defendant_account_id = pi_defendant_account_id
    RETURNING dt.defendant_transaction_id INTO po_defendant_transaction_id;

    IF po_defendant_transaction_id IS NULL THEN
        RAISE EXCEPTION 'p_create_defendant_transaction: imposition does not belong to the supplied account'
            USING ERRCODE = 'P5105';
    END IF;

EXCEPTION
    WHEN SQLSTATE 'P5101' OR SQLSTATE 'P5102' OR SQLSTATE 'P5104' OR SQLSTATE 'P5105' THEN
        RAISE;
    WHEN OTHERS THEN
        RAISE EXCEPTION 'p_create_defendant_transaction: write-off transaction insert failed'
            USING ERRCODE = SQLSTATE;
END;
$procedure$;

COMMENT ON PROCEDURE p_create_defendant_transaction IS
    'Records one write-off transaction for an imposition on the supplied defendant account and returns the transaction ID.';
