/**
 * OPAL Program
 *
 * MODULE      : V1_413__fix_legacy_defendant_type_dev_data.sql
 *
 * DESCRIPTION : Align legacy parent-or-guardian dev draft accounts with the
 *               defendant type supported by draft-account PDPO logging.
 *
 * CHANGE HISTORY:
 *
 * Date        Author       Ticket       Nature of Change
 * ----------  -----------  -----------  ----------------------------------------
 * 11/12/2026  Jack Bracey  PO-11858     Correct legacy dev draft-account data.
 */

UPDATE draft_accounts
SET account = jsonb_set(account::jsonb, '{defendant_type}', '"pgToPay"')::json
WHERE account ->> 'defendant_type' = 'parentOrGuardianToPay';
