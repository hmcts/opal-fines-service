INSERT INTO offences_legacy (offence_id, cjs_code, offence_title, date_used_from)
VALUES (9876543200, 'LEGACY001', 'Legacy only integration offence', TIMESTAMP '2020-01-01 00:00:00');

INSERT INTO offences (cjs_code, offence_title, date_used_from)
VALUES
    ('OPALONLY01', 'Opal only integration offence', TIMESTAMP '2020-01-01 00:00:00'),
    ('9876543201', 'Opal offence with numeric code', TIMESTAMP '2020-01-01 00:00:00');
