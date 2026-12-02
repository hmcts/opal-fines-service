-- Requires insert_into_impositions_entity_graph.sql. All setup is rolled back after each test.
-- First account: defendant is debtor. Second account: parent/guardian is debtor.
-- The service's entity graph requires an imposing court for the second imposition too.
UPDATE impositions
SET imposing_court_id = 551001
WHERE imposition_id = 551009;

INSERT INTO parties
(party_id, organisation, title, forenames, surname, birth_date, national_insurance_number,
 address_line_1, address_line_2, address_line_3, address_line_4, address_line_5, postcode,
 telephone_home, telephone_business, telephone_mobile, email_1, email_2)
VALUES (972001, false, 'Ms', 'Test', 'Debtor', '1980-02-03', 'ZZ000000Z',
        'Debtor line 1', 'Debtor line 2', 'Debtor line 3', 'Debtor line 4', 'Debtor line 5',
        'TE1 1ST',
        '01632 960001', '01632 960002', '07700 900001', 'debtor@example.invalid',
        'other@example.invalid'),
       (972002, false, 'Mr', 'Test', 'Defendant', '2010-04-05', NULL,
        'Defendant line 1', NULL, NULL, NULL, NULL, 'TE2 2ST', NULL, NULL, NULL, NULL, NULL),
       (972003, false, 'Dr', 'Test', 'Guardian', '1970-06-07', 'ZZ000001Z',
        'Guardian line 1', 'Guardian line 2', 'Guardian line 3', 'Guardian line 4',
        'Guardian line 5', 'TE3 3ST',
        '01632 960003', '01632 960004', '07700 900002', 'guardian@example.invalid',
        'guardian2@example.invalid');

INSERT INTO defendant_account_parties
(defendant_account_party_id, defendant_account_id, party_id, association_type, debtor)
VALUES (972010, 551002, 972001, 'Defendant', true),
       (972011, 551008, 972002, 'Defendant', false),
       (972012, 551008, 972003, 'Parent/Guardian', true);

INSERT INTO debtor_detail
(party_id, vehicle_make, vehicle_registration, employer_name, employer_address_line_1,
 employer_address_line_2, employer_address_line_3, employer_address_line_4, employer_address_line_5,
 employer_postcode, employee_reference)
SELECT party_id,
       'Test make',
       'TEST-REG',
       'Test Employer',
       'Employer line 1',
       'Employer line 2',
       'Employer line 3',
       'Employer line 4',
       'Employer line 5',
       'TE4 4ST',
       'TEST-EMP'
FROM parties
WHERE party_id IN (972001, 972003);

-- Insert aliases out of sequence to prove slot selection uses sequence_number.
INSERT INTO aliases (alias_id, party_id, sequence_number, forenames, surname)
VALUES (972020, 972001, 5, 'Alias', 'Five'),
       (972021, 972001, 2, 'Alias', 'Two'),
       (972022, 972001, 4, 'Alias', 'Four'),
       (972023, 972001, 1, 'Alias', 'One'),
       (972024, 972001, 3, 'Alias', 'Three'),
       (972025, 972003, 2, 'Guardian', 'Alias');
