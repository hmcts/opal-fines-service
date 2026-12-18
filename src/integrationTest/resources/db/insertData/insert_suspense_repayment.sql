INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES (32759, 'Suspense repayment test unit', 'T584', 'Accounting Division', false),
       (32760, 'Other suspense test unit', 'T585', 'Accounting Division', false);

INSERT INTO court_fees (court_fee_id, business_unit_id, court_fee_code, description, amount, stats_code)
VALUES (9970001058401, 32759, 'T584-F', 'Suspense repayment test fee', 50.00, 'T584-F');

INSERT INTO suspense_accounts (suspense_account_id, business_unit_id, account_number)
VALUES (9980001058401, 32759, 'PO10584-A');

INSERT INTO suspense_items (suspense_item_id, suspense_account_id, suspense_item_number, suspense_item_type,
                            created_date, payment_method, court_fee_id, version_number)
VALUES (9990001058401, 9980001058401, 1, 'CF', TIMESTAMP '2026-12-01 09:00:00', 'CT', 9970001058401, NULL),
       (9990001058402, 9980001058401, 2, 'UN', TIMESTAMP '2026-12-01 09:00:00', 'CT', NULL, 7);

INSERT INTO suspense_transactions (suspense_transaction_id, suspense_item_id, posted_date, transaction_type, amount)
VALUES (9994001058401, 9990001058401, TIMESTAMP '2026-12-01 09:00:00', 'CF', 250.00),
       (9994001058402, 9990001058402, TIMESTAMP '2026-12-01 09:00:00', 'UN', 100.00);

INSERT INTO court_fees_received (court_fee_received_id, business_unit_id, court_fee_id, overpayment,
                                 suspense_transaction_id, number_of_items)
VALUES (9997001058401, 32759, 9970001058401, false, 9994001058401, 5);
