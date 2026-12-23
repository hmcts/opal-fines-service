INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES (12463, 'Creditor Notes Version Test', 'CN63', 'Area', false);

-- The request supplies If-Match: "2", which is stale against the persisted version 3.
INSERT INTO creditor_accounts (
    creditor_account_id, business_unit_id, account_number, creditor_account_type,
    prosecution_service, repayment, hold_payout, pay_by_bacs, version_number
) VALUES (99000000124631, 12463, 'CREDITOR-NOTES', 'CF', false, false, false, false, 3);
