DELETE FROM notes WHERE associated_record_type = 'suspense_items'
    AND associated_record_id IN ('9990001058401', '9990001058402');
DELETE FROM control_totals WHERE business_unit_id = 32759;
DELETE FROM court_fees_received WHERE business_unit_id = 32759;
DELETE FROM creditor_transactions WHERE creditor_account_id IN (
    SELECT creditor_account_id FROM creditor_accounts WHERE business_unit_id = 32759
);
WITH deleted_creditors AS (
    DELETE FROM creditor_accounts WHERE business_unit_id = 32759 RETURNING minor_creditor_party_id
)
DELETE FROM parties WHERE party_id IN (SELECT minor_creditor_party_id FROM deleted_creditors);
DELETE FROM account_number_index WHERE business_unit_id = 32759;
DELETE FROM suspense_transactions WHERE suspense_item_id IN (9990001058401, 9990001058402);
DELETE FROM suspense_items WHERE suspense_item_id IN (9990001058401, 9990001058402);
DELETE FROM suspense_accounts WHERE suspense_account_id = 9980001058401;
DELETE FROM court_fees WHERE court_fee_id = 9970001058401;
DELETE FROM business_units WHERE business_unit_id IN (32759, 32760);
