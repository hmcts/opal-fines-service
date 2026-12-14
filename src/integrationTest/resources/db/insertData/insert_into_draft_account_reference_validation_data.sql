INSERT INTO local_justice_areas_legacy (
    local_justice_area_id,
    name,
    address_line_1,
    address_line_2,
    address_line_3,
    postcode,
    lja_type,
    address_line_4,
    address_line_5,
    end_date
)
VALUES
    (
        32001,
        'Draft Account Validation LJA',
        '1 Validation Street',
        NULL,
        NULL,
        'VA1 1AA',
        'LJA',
        NULL,
        NULL,
        NULL
    ),
    (
        32002,
        'Draft Account Validation Crown Court',
        '2 Validation Street',
        NULL,
        NULL,
        'VA2 2BB',
        'CRWCRT',
        NULL,
        NULL,
        NULL
    ),
    (
        32003,
        'Draft Account Validation SJ Court',
        '3 Validation Street',
        NULL,
        NULL,
        'VA3 3CC',
        'SJCRT',
        NULL,
        NULL,
        NULL
    );

INSERT INTO local_justice_areas (
    local_justice_area_id,
    name,
    address_line_1,
    address_line_2,
    address_line_3,
    postcode,
    address_line_4,
    address_line_5,
    end_date,
    lja_type
)
SELECT
    local_justice_area_id,
    name,
    address_line_1,
    address_line_2,
    address_line_3,
    postcode,
    address_line_4,
    address_line_5,
    end_date,
    lja_type
FROM local_justice_areas_legacy
WHERE local_justice_area_id IN (32001, 32002, 32003)
ON CONFLICT (local_justice_area_id) DO NOTHING;

INSERT INTO prosecutors_legacy (
    prosecutor_id,
    name,
    prosecutor_code,
    address_line_1,
    address_line_2,
    address_line_3,
    address_line_4,
    address_line_5,
    postcode,
    end_date
)
VALUES
    (
        9210,
        'Legacy Draft Account Validation Prosecutor',
        '9210',
        '4 Validation Street',
        NULL,
        NULL,
        NULL,
        NULL,
        'VP1 1VP',
        NULL
    ),
    (
        9211,
        'Legacy Only Draft Account Prosecutor',
        '9211',
        '5 Validation Street',
        NULL,
        NULL,
        NULL,
        NULL,
        'VP2 2VP',
        NULL
    );

INSERT INTO prosecutors
(
    prosecutor_code,
    name,
    address_line_1,
    address_line_2,
    address_line_3,
    address_line_4,
    address_line_5,
    postcode,
    end_date
)
VALUES
    (
        '9210',
        'Draft Account Validation Prosecutor',
        '6 Validation Street',
        NULL,
        NULL,
        NULL,
        NULL,
        'VP3 3VP',
        NULL
    ),
    (
        '9212',
        'Opal Only Draft Account Prosecutor',
        '7 Validation Street',
        NULL,
        NULL,
        NULL,
        NULL,
        'VP4 4VP',
        NULL
    );
