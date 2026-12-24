DELETE FROM defendant_accounts
WHERE defendant_account_id IN (11365001, 11365002);

DELETE FROM court_fees
WHERE court_fee_id IN (11365001, 11365002);

DELETE FROM suspense_accounts
WHERE suspense_account_id = 11365001;
