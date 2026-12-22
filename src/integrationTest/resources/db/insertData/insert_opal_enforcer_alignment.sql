INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
VALUES (31001, 'Enforcer alignment test', '3101', 'Accounting Division');

INSERT INTO enforcers_legacy (enforcer_id, business_unit_id, enforcer_code, name)
VALUES (8831001, 31001, 31001, 'Legacy alignment enforcer');

INSERT INTO enforcers (enforcer_code, name, name_cy, address_line_1, address_line_2, address_line_3,
                      address_line_4, address_line_5, address_line_1_cy, address_line_2_cy, address_line_3_cy,
                      address_line_4_cy, address_line_5_cy, postcode, warrant_reference_sequence,
                      warrant_register_sequence)
VALUES (31001, 'Alpha alignment enforcer', 'Gorfodwr cyntaf', 'Test address one', 'Test address two', 'Test address three',
        'Test address four', 'Test address five', 'Cyfeiriad un', 'Cyfeiriad dau', 'Cyfeiriad tri',
        'Cyfeiriad pedwar', 'Cyfeiriad pump', 'GIR 0AA', 'ALIGN/001', 123),
       (31002, 'Beta alignment enforcer', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
        NULL, NULL, NULL);
