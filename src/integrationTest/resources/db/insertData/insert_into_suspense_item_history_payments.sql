-- Durable payer Parties for manual payment scenarios.
INSERT INTO parties (party_id, organisation, title, forenames, surname, organisation_name, address_line_1, address_line_2, address_line_3, postcode) VALUES
(990000001136701, TRUE, NULL, NULL, NULL, 'Transaction Payer', NULL, NULL, NULL, NULL);
INSERT INTO miscellaneous_accounts (miscellaneous_account_id, business_unit_id, account_number, party_id) VALUES
(990000001136701, 29101, 'HISTORY-1', 990000001136701);
INSERT INTO suspense_items (
    suspense_item_id, suspense_account_id, suspense_item_number, suspense_item_type, created_date, version_number
) VALUES
    (99000000979700, 99000000979601, 100001, 'UN', '2026-11-03 10:00:00', 1),
    (99000000979701, 99000000979601, 100002, 'MS', '2026-11-03 10:00:00', 1);

INSERT INTO tills (till_id, business_unit_id, till_number, owned_by, source) VALUES
    (99000000979701, 29101, 1, 'HISTORY', 'NATWEST'),
    (99000000979702, 29101, 2, 'HISTORY', NULL),
    (99000000979703, 29102, 1, 'HISTORY', 'DWP');

INSERT INTO payments_in (
    payment_in_id, till_id, payment_amount, payment_date, payment_method, destination_type, receipt, allocated,
    auto_payment
) VALUES
    (99000000979701, 99000000979701, 10, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE),
    (99000000979702, 99000000979701, 20, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE),
    (99000000979703, 99000000979702, 30, '2026-11-03', 'CQ', 'S', FALSE, TRUE, FALSE),
    (99000000979704, 99000000979702, 40, '2026-11-03', 'NC', 'S', FALSE, TRUE, FALSE),
    (99000000979705, 99000000979702, 50, '2026-11-03', 'PO', 'S', FALSE, TRUE, FALSE),
    (99000000979708, 99000000979703, 80, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE),
    (99000000979713, 99000000979701, 13, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE),
    (99000000979714, 99000000979702, 14, '2026-11-03', 'CT', 'S', FALSE, TRUE, FALSE);

-- Include references which must not be interpreted as linked payments.
INSERT INTO suspense_transactions (
    suspense_transaction_id, suspense_item_id, posted_date, transaction_type, amount, associated_record_type, associated_record_id, additional_information
) VALUES
    (99000000979701, 99000000979700, '2026-11-03 11:00:00', 'UN', 10, NULL, NULL, '{"originator_reference":"BANK-REFERENCE","payment_in_id":99000000979701,"transfer_source":"NATWEST"}'),
    (99000000979702, 99000000979700, '2026-11-03 11:00:00', 'UN', 20, NULL, NULL, '{"originator_reference":"FLAT-REFERENCE","payment_in_id":99000000979702,"transfer_source":"NATWEST"}'),
    (99000000979703, 99000000979700, '2026-11-03 11:00:00', 'UN', 30, NULL, NULL, '{"payment_reference":"CHEQUE-123","transfer_source":"ALLPAY","suspense_reason_detail":"Payer unknown","payment_received_from":"T","payment_in_id":99000000979703}'),
    (99000000979704, 99000000979700, '2026-11-03 11:00:00', 'UN', 40, NULL, NULL, '{"payment_received_from":"D","payment_reference":"CASH-456","transfer_source":"OTHER","suspense_reason_detail":"No account reference","payment_in_id":99000000979704}'),
    (99000000979705, 99000000979700, '2026-11-03 11:00:00', 'UN', 50, NULL, NULL, '{"payment_in_id":99000000979705,"payment_received_from":null,"transfer_source":null}'),
    (99000000979706, 99000000979700, '2026-11-03 11:00:00', 'UN', 60, NULL, 'NON-NUMERIC', NULL),
    (99000000979707, 99000000979700, '2026-11-03 11:00:00', 'UN', 70, 'defendant_accounts', '99000000979701', NULL),
    (99000000979708, 99000000979700, '2026-11-03 11:00:00', 'UN', 80, NULL, '99000000979708', '{"originator_reference":"OTHER-UNIT-SECRET"}'),
    (99000000979709, 99000000979700, '2026-11-03 11:00:00', 'XF', -10, NULL, NULL, '{"originator_reference":"BANK-REFERENCE","payment_in_id":99000000979701,"transfer_source":"NATWEST"}'),
    (99000000979710, 99000000979700, '2026-11-03 11:00:00', 'CF', 30, NULL, NULL, '{"payment_reference":"CHEQUE-123","transfer_source":"ALLPAY","suspense_reason_detail":"Payer unknown","payment_received_from":"T","payment_in_id":99000000979703}'),
    (99000000979711, 99000000979701, '2026-11-03 11:00:00', 'UN', 30, NULL, NULL, '{"payment_reference":"CHEQUE-123","transfer_source":"ALLPAY","suspense_reason_detail":"Payer unknown","payment_received_from":"T","payment_in_id":99000000979703}'),
    (99000000979712, 99000000979700, '2026-11-03 11:00:00', 'UN', 120, NULL, '99000000979999', NULL),
    (99000000979713, 99000000979700, '2026-11-03 11:00:00', 'UN', 13, NULL, NULL, '{"originator_reference":null,"payment_in_id":99000000979713,"transfer_source":"NATWEST"}'),
    (99000000979714, 99000000979700, '2026-11-03 11:00:00', 'UN', 14, NULL, NULL, '{"payment_reference":"APPLICANT-789","payment_received_from":"A","payment_in_id":99000000979714,"transfer_source":null}'),
    (99000000979715, 99000000979700, '2026-11-03 11:00:00', 'XP', -10, NULL, NULL, '{"originator_reference":"BANK-REFERENCE","payment_in_id":99000000979701,"transfer_source":"NATWEST"}');

-- Deliberately conflicting live-payment metadata must never replace the transaction snapshot.
INSERT INTO payments_in (
    payment_in_id, till_id, payment_amount, payment_date, payment_method, destination_type,
    receipt, allocated, auto_payment, additional_information
) VALUES
    (99000000979716, 99000000979701, 10, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE,
     '{"originator_reference":"PAYMENT-ORIGIN","transfer_source":"OTHER"}'),
    (99000000979717, 99000000979701, 10, '2026-11-03', 'CQ', 'S', FALSE, TRUE, FALSE,
     '{"payment_received_from":"D","payment_reference":"PAYMENT-REF","transfer_source":"OTHER","suspense_reason_detail":"Payment reason","payer_type":"Organisation","payer_details":{"organisation":{"organisation_name":"Payment Payer"}}}'),
    (99000000979718, 99000000979701, 10, '2026-11-03', 'CT', 'S', FALSE, TRUE, TRUE,
     '{"originator_reference":"PAYMENT-ONLY","payment_reference":"PAYMENT-ONLY","payment_received_from":"D","transfer_source":"OTHER","suspense_reason_detail":"Payment-only reason"}');
INSERT INTO suspense_transactions (
    suspense_transaction_id, suspense_item_id, posted_date, transaction_type, amount, associated_record_type, associated_record_id, additional_information
) VALUES
    (99000000979716, 99000000979700, '2026-11-03 11:00:00', 'UN', 10, NULL, NULL, '{"originator_reference":"TRANSACTION-ORIGIN","payment_in_id":99000000979716,"transfer_source":"NATWEST"}'),
    (99000000979717, 99000000979700, '2026-11-03 11:00:00', 'OF', 10, 'miscellaneous_accounts', '990000001136701', '{"payment_received_from":"T","payment_reference":"TRANSACTION-REF","transfer_source":"ALLPAY","payer_type":"Organisation","payer_details":{"organisation":{"organisation_name":"Transaction Payer"}},"payment_in_id":99000000979717}'),
    (99000000979718, 99000000979700, '2026-11-03 11:00:00', 'UN', 10, NULL, NULL, '{"payment_in_id":99000000979718,"originator_reference":null,"transfer_source":"NATWEST"}'),
    (99000000979719, 99000000979700, '2026-11-03 11:00:00', 'UN', 10, NULL, NULL, '{"payment_received_from":"A","payment_reference":"TRANSACTION-WRAPPED","transfer_source":"DWP","suspense_reason_detail":"Transaction reason","payment_in_id":99000000979717}');

-- Durable producer contract: payment method belongs to the Suspense Item.
UPDATE suspense_items SET payment_method = 'NC' WHERE suspense_item_id BETWEEN 99000000979700 AND 99000000979701;

-- A missing snapshot must never be reconstructed from live Payment In metadata.
UPDATE suspense_transactions SET additional_information = NULL WHERE suspense_transaction_id = 99000000979718;

-- Exercise both supported snapshot envelopes, including a root received-from value.
UPDATE suspense_transactions
SET additional_information = json_build_object('additional_information', additional_information)
WHERE suspense_transaction_id = 99000000979719;
UPDATE suspense_transactions
SET additional_information = json_build_object(
    'payment_received_from', 'T',
    'additional_information', additional_information::jsonb - 'payment_received_from'
)
WHERE suspense_transaction_id = 99000000979703;

-- Separate durable items prove that optional metadata does not affect payment-method mapping.
INSERT INTO suspense_items (
    suspense_item_id, suspense_account_id, suspense_item_number, suspense_item_type,
    created_date, version_number, payment_method
) VALUES
    (99000000979702, 99000000979601, 100011, 'UN', '2026-11-03 10:00:00', 1, 'CQ'),
    (99000000979703, 99000000979601, 100012, 'UN', '2026-11-03 10:00:00', 1, 'PO');

-- These payments have no originating Payment In or Till records.
INSERT INTO suspense_transactions (
    suspense_transaction_id, suspense_item_id, posted_date, transaction_type, amount, additional_information
) VALUES
    (99000000979720, 99000000979702, '2026-11-03 11:00:00', 'UN', 10,
     '{"payment_in_id":99000000979720,"payment_received_from":null}'),
    (99000000979721, 99000000979703, '2026-11-03 11:00:00', 'UN', 10,
     '{"payment_in_id":99000000979721,"payment_received_from":null}');
