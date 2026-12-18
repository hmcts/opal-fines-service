DELETE FROM creditor_accounts WHERE creditor_account_id BETWEEN 9260201 AND 9260203
    OR creditor_account_id BETWEEN 9260301 AND 9260303;
DELETE FROM configuration_items WHERE configuration_item_id BETWEEN 9260301 AND 9260303;
DELETE FROM major_creditors WHERE major_creditor_id BETWEEN 9260201 AND 9260203;
DELETE FROM defendant_account_parties WHERE defendant_account_party_id BETWEEN 9260101 AND 9260103;
DELETE FROM parties WHERE party_id BETWEEN 9260101 AND 9260103;
DELETE FROM defendant_accounts WHERE defendant_account_id BETWEEN 9260101 AND 9260103;
DELETE FROM business_units WHERE business_unit_id BETWEEN 32601 AND 32603;
