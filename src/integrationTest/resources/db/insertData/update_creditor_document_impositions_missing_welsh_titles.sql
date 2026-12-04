-- Requires the imposition entity-graph fixture and update_creditor_document_impositions.sql.
-- Rolled back with the test transaction. English titles must be used for both languages.
UPDATE results_legacy
SET result_title_cy = NULL
WHERE result_id = 'IGR001';
UPDATE offences_legacy
SET offence_title_cy = NULL
WHERE offence_id = 5510;
