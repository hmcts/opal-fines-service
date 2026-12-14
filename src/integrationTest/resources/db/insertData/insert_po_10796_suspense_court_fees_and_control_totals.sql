DELETE FROM control_totals WHERE business_unit_id IN (32761, 32762);
DELETE FROM court_fees_received WHERE business_unit_id IN (32761, 32762);
DELETE FROM suspense_transactions
WHERE suspense_item_id IN (9990001079601, 9990001079602);
DELETE FROM suspense_items WHERE suspense_item_id IN (9990001079601, 9990001079602);
DELETE FROM suspense_accounts WHERE suspense_account_id IN (9980001079601, 9980001079602);
DELETE FROM court_fees WHERE court_fee_id IN (9970001079601, 9970001079602);
DELETE FROM business_units WHERE business_unit_id IN (32761, 32762);

INSERT INTO business_units (
    business_unit_id,
    business_unit_name,
    business_unit_code,
    business_unit_type,
    welsh_language
) VALUES
    (32761, 'PO-10796 Integration Success', 'P796', 'Accounting Division', false),
    (32762, 'PO-10796 Integration Stale', 'P797', 'Accounting Division', false);

INSERT INTO court_fees (
    court_fee_id,
    business_unit_id,
    court_fee_code,
    description,
    amount,
    stats_code
) VALUES
    (9970001079601, 32761, 'P796-S', 'PO-10796 success fee', 50.00, 'P796-S'),
    (9970001079602, 32762, 'P797-S', 'PO-10796 stale fee', 50.00, 'P797-S');

INSERT INTO suspense_accounts (suspense_account_id, business_unit_id, account_number) VALUES
    (9980001079601, 32761, 'PO10796-SUCCESS'),
    (9980001079602, 32762, 'PO10796-STALE');

INSERT INTO suspense_items (
    suspense_item_id,
    suspense_account_id,
    suspense_item_number,
    suspense_item_type,
    created_date,
    payment_method,
    court_fee_id,
    version_number
) VALUES
    (9990001079601, 9980001079601, 1, 'CF', TIMESTAMP '2026-12-01 09:00:00', 'CT', 9970001079601, 1),
    (9990001079602, 9980001079602, 1, 'CF', TIMESTAMP '2026-12-01 09:00:00', 'CT', 9970001079602, 1);

INSERT INTO suspense_transactions (
    suspense_transaction_id,
    suspense_item_id,
    posted_date,
    transaction_type,
    amount
) VALUES
    (9994001079601, 9990001079601, TIMESTAMP '2026-12-01 09:00:00', 'CF', 275.00),
    (9994001079602, 9990001079601, TIMESTAMP '2026-12-01 09:01:00', 'RP', -100.00),
    (9994001079603, 9990001079602, TIMESTAMP '2026-12-01 09:00:00', 'CF', 275.00),
    (9994001079604, 9990001079602, TIMESTAMP '2026-12-01 09:01:00', 'RP', -100.00);

INSERT INTO court_fees_received (
    court_fee_received_id,
    business_unit_id,
    court_fee_id,
    overpayment,
    suspense_transaction_id,
    number_of_items
) VALUES
    (9997001079601, 32761, 9970001079601, false, 9994001079601, 1),
    (9997001079602, 32762, 9970001079602, false, 9994001079603, 1);
