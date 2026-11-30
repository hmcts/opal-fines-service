-- PO-10322: reverse the VPFPO queue fixture and remove drafts created by its tests.
-- The BUs below are owned exclusively by insert_into_vpfpo_draft_account_queue.sql.
-- Remove dependent records first; do not reset shared sequences or delete shared BU data.

DELETE FROM draft_accounts
WHERE business_unit_id IN (31901, 31902, 31903, 31904, 31905);

DELETE FROM creditor_accounts
WHERE creditor_account_id IN (991032250001, 991032250002);

DELETE FROM configuration_items
WHERE configuration_item_id IN (
    991032210001, 991032210002, 991032210003, 991032210004,
    991032210005, 991032210006, 991032210007, 991032210008
);

DELETE FROM courts_legacy
WHERE court_id IN (991032220001, 991032220002, 991032220003, 991032220004, 991032220005, 991032220006);

DELETE FROM courts
WHERE court_id IN (991032220001, 991032220002, 991032220003, 991032220004, 991032220005, 991032220006);

DELETE FROM results_legacy
WHERE result_id = 'VPFPI';

DELETE FROM offences_legacy
WHERE offence_id = 10322001;

DELETE FROM prosecutors_legacy
WHERE prosecutor_id = 31810;

DELETE FROM local_justice_areas
WHERE local_justice_area_id IN (31801, 31802, 31803, 31804, 31805);

DELETE FROM business_units
WHERE business_unit_id IN (31901, 31902, 31903, 31904, 31905);
