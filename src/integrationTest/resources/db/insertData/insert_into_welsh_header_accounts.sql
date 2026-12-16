-- Isolated accounts for the three nullable Welsh-language values and both creditor view branches.
INSERT INTO business_units
    (business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES
    (32601, 'Welsh header true', 'WLT', 'Area', TRUE),
    (32602, 'Welsh header false', 'WLF', 'Area', FALSE),
    (32603, 'Welsh header null', 'WLN', 'Area', NULL);

INSERT INTO defendant_accounts
    (defendant_account_id, business_unit_id, account_number, account_type, account_status,
     amount_imposed, amount_paid, account_balance, collection_order, version_number)
VALUES
    (9260101, 32601, 'WDA1', 'Fine', 'L', 150.00, 50.00, 100.00, TRUE, 7),
    (9260102, 32602, 'WDA2', 'Fine', 'L', 150.00, 50.00, 100.00, TRUE, 7),
    (9260103, 32603, 'WDA3', 'Fine', 'L', 150.00, 50.00, 100.00, TRUE, 7);

INSERT INTO parties (party_id, organisation, organisation_name)
VALUES
    (9260101, TRUE, 'Welsh header organisation'),
    (9260102, TRUE, 'Welsh header organisation'),
    (9260103, TRUE, 'Welsh header organisation');

INSERT INTO defendant_account_parties
    (defendant_account_party_id, defendant_account_id, party_id, association_type, debtor)
VALUES
    (9260101, 9260101, 9260101, 'Defendant', TRUE),
    (9260102, 9260102, 9260102, 'Defendant', TRUE),
    (9260103, 9260103, 9260103, 'Defendant', TRUE);

INSERT INTO major_creditors (major_creditor_id, business_unit_id, major_creditor_code, name)
VALUES
    (9260201, 32601, 'WH1', 'Welsh header creditor'),
    (9260202, 32602, 'WH2', 'Welsh header creditor'),
    (9260203, 32603, 'WH3', 'Welsh header creditor');

INSERT INTO configuration_items (configuration_item_id, item_name, business_unit_id, item_values)
VALUES
    (9260301, 'CENTRAL_FUND_ACCOUNT', 32601, '{"name":"Welsh header central fund"}'),
    (9260302, 'CENTRAL_FUND_ACCOUNT', 32602, '{"name":"Welsh header central fund"}'),
    (9260303, 'CENTRAL_FUND_ACCOUNT', 32603, '{"name":"Welsh header central fund"}');

INSERT INTO creditor_accounts
    (creditor_account_id, business_unit_id, account_number, creditor_account_type, prosecution_service,
     major_creditor_id, repayment, hold_payout, pay_by_bacs, version_number)
VALUES
    (9260201, 32601, 'WMJ1', 'MJ', FALSE, 9260201, FALSE, FALSE, FALSE, 7),
    (9260202, 32602, 'WMJ2', 'MJ', FALSE, 9260202, FALSE, FALSE, FALSE, 7),
    (9260203, 32603, 'WMJ3', 'MJ', FALSE, 9260203, FALSE, FALSE, FALSE, 7),
    (9260301, 32601, 'WCF1', 'CF', FALSE, NULL, FALSE, FALSE, FALSE, 7),
    (9260302, 32602, 'WCF2', 'CF', FALSE, NULL, FALSE, FALSE, FALSE, 7),
    (9260303, 32603, 'WCF3', 'CF', FALSE, NULL, FALSE, FALSE, FALSE, 7);
