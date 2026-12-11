-- Dedicated synthetic fixtures for DefendantAccountRepositoryIntegrationTest.
-- @Transactional rolls back all inserts after each test.
-- Account 970010 has a nondebtor defendant and a debtor parent/guardian;
-- 970011 has no debtor; 970012 deliberately has two; 970013 has a distinct debtor.
INSERT INTO business_units
(business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES (970, 'Debtor Party Test Unit', 'DPT', 'Area', false);

INSERT INTO defendant_accounts
(defendant_account_id, business_unit_id, account_number, amount_imposed,
 amount_paid, account_balance, account_status, account_type, version_number)
VALUES (970010, 970, 'DP970010', 100.00, 0.00, 100.00, 'L', 'Fine', 0),
       (970011, 970, 'DP970011', 100.00, 0.00, 100.00, 'L', 'Fine', 0),
       (970012, 970, 'DP970012', 100.00, 0.00, 100.00, 'L', 'Fine', 0),
       (970013, 970, 'DP970013', 100.00, 0.00, 100.00, 'L', 'Fine', 0);

INSERT INTO parties (party_id, organisation, surname)
VALUES (970020, false, 'Nondebtor Defendant'),
       (970021, false, 'Debtor Guardian'),
       (970022, false, 'Nondebtor Party'),
       (970023, false, 'First Debtor'),
       (970024, false, 'Second Debtor'),
       (970025, false, 'Other Debtor');

INSERT INTO defendant_account_parties
(defendant_account_party_id, defendant_account_id, party_id, association_type, debtor)
VALUES (970030, 970010, 970020, 'Defendant', false),
       (970031, 970010, 970021, 'Parent/Guardian', true),
       (970032, 970011, 970022, 'Defendant', false),
       (970033, 970012, 970023, 'Defendant', true),
       (970034, 970012, 970024, 'Parent/Guardian', true),
       (970035, 970013, 970025, 'Defendant', true);
