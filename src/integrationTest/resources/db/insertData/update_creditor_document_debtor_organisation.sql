-- Requires insert_creditor_document_debtor.sql. Rolled back with the test transaction.
UPDATE parties
SET organisation              = true,
    organisation_name         = 'Test Debtor Organisation',
    title                     = NULL,
    forenames                 = NULL,
    surname                   = NULL,
    birth_date                = NULL,
    national_insurance_number = NULL
WHERE party_id = 972001;
UPDATE aliases
SET organisation_name = 'Test Organisation Alias'
WHERE alias_id = 972023;
