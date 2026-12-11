/**
 * OPAL Program
 *
 * MODULE      : alter_defendant_transactions_text.sql
 *
 * DESCRIPTION : Widen defendant transaction text to retain complete Admin Write Off details.
 *
 * CHANGE HISTORY:
 *
 * Date        Author        Version       Nature of Change
 * ----------  ------------  ------------  ----------------------------------------
 * 08/12/2026  P Brumby      1.0           PO-12493 - Widen defendant transaction text from 50 to 100 characters.
 */

ALTER TABLE defendant_transactions
    ALTER COLUMN text TYPE VARCHAR(100);
