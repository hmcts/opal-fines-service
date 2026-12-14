DELETE FROM control_totals WHERE business_unit_id IN (32761, 32762);
DELETE FROM court_fees_received WHERE business_unit_id IN (32761, 32762);
DELETE FROM suspense_transactions
WHERE suspense_item_id IN (9990001079601, 9990001079602);
DELETE FROM suspense_items WHERE suspense_item_id IN (9990001079601, 9990001079602);
DELETE FROM suspense_accounts WHERE suspense_account_id IN (9980001079601, 9980001079602);
DELETE FROM court_fees WHERE court_fee_id IN (9970001079601, 9970001079602);
DELETE FROM business_units WHERE business_unit_id IN (32761, 32762);
