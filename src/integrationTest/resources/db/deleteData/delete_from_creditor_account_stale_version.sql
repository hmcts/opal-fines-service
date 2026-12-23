DELETE FROM notes
WHERE associated_record_type = 'creditor_accounts' AND associated_record_id = '99000000124631';

DELETE FROM creditor_accounts WHERE creditor_account_id = 99000000124631 AND business_unit_id = 12463;

DELETE FROM business_units WHERE business_unit_id = 12463;
