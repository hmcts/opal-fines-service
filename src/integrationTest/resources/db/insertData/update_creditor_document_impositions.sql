-- Requires insert_into_impositions_entity_graph.sql; changes only its synthetic fixture rows.
-- The test transaction rolls back this setup and the original inserts after each test.
UPDATE results_legacy
SET result_title_cy = 'Welsh result title'
WHERE result_id = 'IGR001';
UPDATE offences_legacy
SET offence_title_cy = 'Welsh offence title'
WHERE offence_id = 5510;

UPDATE major_creditors_legacy
SET address_line_2 = 'Major line 2',
    address_line_3 = 'Major line 3',
    address_line_4 = 'Major line 4',
    address_line_5 = 'Major line 5'
WHERE major_creditor_id = 551003;

UPDATE parties
SET address_line_2 = 'Minor line 2',
    address_line_3 = 'Minor line 3',
    address_line_4 = 'Minor line 4',
    address_line_5 = 'Minor line 5',
    postcode       = 'TE1 1ST'
WHERE party_id = 551006;

UPDATE impositions
SET imposed_amount = -250.00,
    offence_code   = 'IGNORED',
    offence_title  = 'Ignored stored offence title'
WHERE imposition_id = 551005;
UPDATE impositions
SET imposed_amount = -80.00,
    imposing_court_id = 551001,
    offence_id        = NULL,
    offence_code      = 'DOC-OFF',
    offence_title     = 'Stored offence title'
WHERE imposition_id = 551009;
