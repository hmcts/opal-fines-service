/**
* OPAL Program
*
* MODULE      : populate_nle_document_headers.sql
*
* DESCRIPTION : Populate NLE with fabricated DOCUMENT_HEADERS reference data.
*               This dataset is for NLE testing only; it is not client or production data.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    ----------  --------    ------------------------------------------------------------
* 14/12/2026    TT          1.0         PO-11363 - Add NLE-only dummy document header data.
*
**/

INSERT INTO document_headers (
      business_unit_id
    , name_en
    , name_cy
    , address_en
    , address_cy
    , postcode
    , telephone_1
    , telephone_2
    , email_address
)
VALUES
    (5, 'Header name 5', NULL, '{"address_line_1":"Address Line 1 - 5","address_line_2":"Address Line 2 - 5","address_line_3":"Address Line 3 - 5","address_line_4":"Address Line 4 - 5","address_line_5":"Address Line 5 - 5"}'::json, NULL, 'M2 1RR', '01632 960764', '01632 960505', '5@company.com'),
    (8, 'Header name 8', NULL, '{"address_line_1":"Address Line 1 - 8","address_line_2":"Address Line 2 - 8","address_line_3":"Address Line 3 - 8","address_line_4":"Address Line 4 - 8","address_line_5":"Address Line 5 - 8"}'::json, NULL, 'LS8 7BT', '01632 960690', NULL, '8@company.com'),
    (9, 'Header name 9', NULL, '{"address_line_1":"Address Line 1 - 9","address_line_2":"Address Line 2 - 9","address_line_3":"Address Line 3 - 9","address_line_4":"Address Line 4 - 9","address_line_5":"Address Line 5 - 9"}'::json, NULL, 'G3 8WX', '01632 960386', NULL, '9@company.com'),
    (10, 'Header name 10', NULL, '{"address_line_1":"Address Line 1 - 10","address_line_2":"Address Line 2 - 10","address_line_3":"Address Line 3 - 10","address_line_4":"Address Line 4 - 10","address_line_5":"Address Line 5 - 10"}'::json, NULL, 'NR2 5LE', '01632 960120', NULL, '10@company.com'),
    (11, 'Header name 11', NULL, '{"address_line_1":"Address Line 1 - 11","address_line_2":"Address Line 2 - 11","address_line_3":"Address Line 3 - 11","address_line_4":"Address Line 4 - 11","address_line_5":"Address Line 5 - 11"}'::json, NULL, 'W6 0AQ', '01632 960763', NULL, '11@company.com'),
    (12, 'Header name 12', NULL, '{"address_line_1":"Address Line 1 - 12","address_line_2":"Address Line 2 - 12","address_line_3":"Address Line 3 - 12","address_line_4":"Address Line 4 - 12","address_line_5":"Address Line 5 - 12"}'::json, NULL, 'CF9 0LH', '01632 960053', '01632 960512', '12@company.com'),
    (14, 'Header name 14', NULL, '{"address_line_1":"Address Line 1 - 14","address_line_2":"Address Line 2 - 14","address_line_3":"Address Line 3 - 14","address_line_4":"Address Line 4 - 14","address_line_5":"Address Line 5 - 14"}'::json, NULL, 'CB2 3ND', '01632 960356', NULL, '14@company.com'),
    (21, 'Header name 21', NULL, '{"address_line_1":"Address Line 1 - 21","address_line_2":"Address Line 2 - 21","address_line_3":"Address Line 3 - 21","address_line_4":"Address Line 4 - 21","address_line_5":"Address Line 5 - 21"}'::json, NULL, 'SE1 7DW', '01632 960725', NULL, '21@company.com'),
    (22, 'Header name 22', NULL, '{"address_line_1":"Address Line 1 - 22","address_line_2":"Address Line 2 - 22","address_line_3":"Address Line 3 - 22","address_line_4":"Address Line 4 - 22","address_line_5":"Address Line 5 - 22"}'::json, NULL, 'PL4 3NY', '01632 960362', NULL, '22@company.com'),
    (24, 'Header name 24', NULL, '{"address_line_1":"Address Line 1 - 24","address_line_2":"Address Line 2 - 24","address_line_3":"Address Line 3 - 24","address_line_4":"Address Line 4 - 24","address_line_5":"Address Line 5 - 24"}'::json, NULL, 'CV6 1PX', '01632 960004', NULL, '24@company.com'),
    (26, 'Header name 26', NULL, '{"address_line_1":"Address Line 1 - 26","address_line_2":"Address Line 2 - 26","address_line_3":"Address Line 3 - 26","address_line_4":"Address Line 4 - 26","address_line_5":"Address Line 5 - 26"}'::json, NULL, 'SE2 0SR', '01632 960660', NULL, '26@company.com'),
    (28, 'Header name 28', NULL, '{"address_line_1":"Address Line 1 - 28","address_line_2":"Address Line 2 - 28","address_line_3":"Address Line 3 - 28","address_line_4":"Address Line 4 - 28","address_line_5":"Address Line 5 - 28"}'::json, NULL, 'CF7 1WU', '01632 960297', NULL, '28@company.com'),
    (29, 'Header name 29', NULL, '{"address_line_1":"Address Line 1 - 29","address_line_2":"Address Line 2 - 29","address_line_3":"Address Line 3 - 29","address_line_4":"Address Line 4 - 29","address_line_5":"Address Line 5 - 29"}'::json, NULL, 'SE9 0WU', '01632 960821', '01632 960529', '29@company.com'),
    (30, 'Header name 30', NULL, '{"address_line_1":"Address Line 1 - 30","address_line_2":"Address Line 2 - 30","address_line_3":"Address Line 3 - 30","address_line_4":"Address Line 4 - 30","address_line_5":"Address Line 5 - 30"}'::json, NULL, 'AB5 6TF', '01632 960857', NULL, '30@company.com'),
    (31, 'Header name 31', NULL, '{"address_line_1":"Address Line 1 - 31","address_line_2":"Address Line 2 - 31","address_line_3":"Address Line 3 - 31","address_line_4":"Address Line 4 - 31","address_line_5":"Address Line 5 - 31"}'::json, NULL, 'NR6 6UX', '01632 960689', NULL, '31@company.com'),
    (36, 'Header name 36', 'Enw pennawd 36', '{"address_line_1":"Address Line 1 - 36","address_line_2":"Address Line 2 - 36","address_line_3":"Address Line 3 - 36","address_line_4":"Address Line 4 - 36","address_line_5":"Address Line 5 - 36"}'::json, '{"address_line_1":"Llinell cyfeiriad 1 - 36","address_line_2":"Llinell cyfeiriad 2 - 36","address_line_3":"Llinell cyfeiriad 3 - 36","address_line_4":"Llinell cyfeiriad 4 - 36","address_line_5":"Llinell cyfeiriad 5 - 36"}'::json, 'L3 4EU', '01632 960123', NULL, '36@company.com'),
    (38, 'Header name 38', NULL, '{"address_line_1":"Address Line 1 - 38","address_line_2":"Address Line 2 - 38","address_line_3":"Address Line 3 - 38","address_line_4":"Address Line 4 - 38","address_line_5":"Address Line 5 - 38"}'::json, NULL, 'W9 3RF', '01632 960246', NULL, '38@company.com'),
    (47, 'Header name 47', NULL, '{"address_line_1":"Address Line 1 - 47","address_line_2":"Address Line 2 - 47","address_line_3":"Address Line 3 - 47","address_line_4":"Address Line 4 - 47","address_line_5":"Address Line 5 - 47"}'::json, NULL, 'NE8 1FX', '01632 960762', NULL, '47@company.com'),
    (52, 'Header name 52', NULL, '{"address_line_1":"Address Line 1 - 52","address_line_2":"Address Line 2 - 52","address_line_3":"Address Line 3 - 52","address_line_4":"Address Line 4 - 52","address_line_5":"Address Line 5 - 52"}'::json, NULL, 'CF2 1YJ', '01632 960709', NULL, '52@company.com'),
    (57, 'Header name 57', NULL, '{"address_line_1":"Address Line 1 - 57","address_line_2":"Address Line 2 - 57","address_line_3":"Address Line 3 - 57","address_line_4":"Address Line 4 - 57","address_line_5":"Address Line 5 - 57"}'::json, NULL, 'OX8 5JF', '01632 960457', NULL, '57@company.com'),
    (60, 'Header name 60', 'Enw pennawd 60', '{"address_line_1":"Address Line 1 - 60","address_line_2":"Address Line 2 - 60","address_line_3":"Address Line 3 - 60","address_line_4":"Address Line 4 - 60","address_line_5":"Address Line 5 - 60"}'::json, '{"address_line_1":"Llinell cyfeiriad 1 - 60","address_line_2":"Llinell cyfeiriad 2 - 60","address_line_3":"Llinell cyfeiriad 3 - 60","address_line_4":"Llinell cyfeiriad 4 - 60","address_line_5":"Llinell cyfeiriad 5 - 60"}'::json, 'W3 3WN', '01632 960049', '01632 960560', '60@company.com'),
    (61, 'Header name 61', NULL, '{"address_line_1":"Address Line 1 - 61","address_line_2":"Address Line 2 - 61","address_line_3":"Address Line 3 - 61","address_line_4":"Address Line 4 - 61","address_line_5":"Address Line 5 - 61"}'::json, NULL, 'YO8 1NF', '01632 960155', NULL, '61@company.com'),
    (65, 'Header name 65', NULL, '{"address_line_1":"Address Line 1 - 65","address_line_2":"Address Line 2 - 65","address_line_3":"Address Line 3 - 65","address_line_4":"Address Line 4 - 65","address_line_5":"Address Line 5 - 65"}'::json, NULL, 'S5 3TY', '01632 960197', NULL, '65@company.com'),
    (66, 'Header name 66', NULL, '{"address_line_1":"Address Line 1 - 66","address_line_2":"Address Line 2 - 66","address_line_3":"Address Line 3 - 66","address_line_4":"Address Line 4 - 66","address_line_5":"Address Line 5 - 66"}'::json, NULL, 'GL4 4WU', '01632 960676', NULL, '66@company.com'),
    (73, 'Header name 73', NULL, '{"address_line_1":"Address Line 1 - 73","address_line_2":"Address Line 2 - 73","address_line_3":"Address Line 3 - 73","address_line_4":"Address Line 4 - 73","address_line_5":"Address Line 5 - 73"}'::json, NULL, 'B3 6HS', '01632 960388', NULL, '73@company.com'),
    (77, 'Header name 77', NULL, '{"address_line_1":"Address Line 1 - 77","address_line_2":"Address Line 2 - 77","address_line_3":"Address Line 3 - 77","address_line_4":"Address Line 4 - 77","address_line_5":"Address Line 5 - 77"}'::json, NULL, 'LS8 0GW', '01632 960942', NULL, '77@company.com'),
    (78, 'Header name 78', NULL, '{"address_line_1":"Address Line 1 - 78","address_line_2":"Address Line 2 - 78","address_line_3":"Address Line 3 - 78","address_line_4":"Address Line 4 - 78","address_line_5":"Address Line 5 - 78"}'::json, NULL, 'OX9 9QT', '01632 960101', NULL, '78@company.com'),
    (82, 'Header name 82', NULL, '{"address_line_1":"Address Line 1 - 82","address_line_2":"Address Line 2 - 82","address_line_3":"Address Line 3 - 82","address_line_4":"Address Line 4 - 82","address_line_5":"Address Line 5 - 82"}'::json, NULL, 'CV8 7YL', '01632 960596', NULL, '82@company.com'),
    (89, 'Header name 89', 'Enw pennawd 89', '{"address_line_1":"Address Line 1 - 89","address_line_2":"Address Line 2 - 89","address_line_3":"Address Line 3 - 89","address_line_4":"Address Line 4 - 89","address_line_5":"Address Line 5 - 89"}'::json, '{"address_line_1":"Llinell cyfeiriad 1 - 89","address_line_2":"Llinell cyfeiriad 2 - 89","address_line_3":"Llinell cyfeiriad 3 - 89","address_line_4":"Llinell cyfeiriad 4 - 89","address_line_5":"Llinell cyfeiriad 5 - 89"}'::json, 'NG8 8FT', '01632 960652', '01632 960589', '89@company.com'),
    (92, 'Header name 92', NULL, '{"address_line_1":"Address Line 1 - 92","address_line_2":"Address Line 2 - 92","address_line_3":"Address Line 3 - 92","address_line_4":"Address Line 4 - 92","address_line_5":"Address Line 5 - 92"}'::json, NULL, 'CF7 0HT', '01632 960351', NULL, '92@company.com'),
    (96, 'Header name 96', NULL, '{"address_line_1":"Address Line 1 - 96","address_line_2":"Address Line 2 - 96","address_line_3":"Address Line 3 - 96","address_line_4":"Address Line 4 - 96","address_line_5":"Address Line 5 - 96"}'::json, NULL, 'B5 2PJ', '01632 960840', NULL, '96@company.com'),
    (97, 'Header name 97', NULL, '{"address_line_1":"Address Line 1 - 97","address_line_2":"Address Line 2 - 97","address_line_3":"Address Line 3 - 97","address_line_4":"Address Line 4 - 97","address_line_5":"Address Line 5 - 97"}'::json, NULL, 'CF4 1SJ', '01632 960253', NULL, '97@company.com'),
    (99, 'Header name 99', NULL, '{"address_line_1":"Address Line 1 - 99","address_line_2":"Address Line 2 - 99","address_line_3":"Address Line 3 - 99","address_line_4":"Address Line 4 - 99","address_line_5":"Address Line 5 - 99"}'::json, NULL, 'NR5 8XE', '01632 960733', NULL, '99@company.com'),
    (103, 'Header name 103', NULL, '{"address_line_1":"Address Line 1 - 103","address_line_2":"Address Line 2 - 103","address_line_3":"Address Line 3 - 103","address_line_4":"Address Line 4 - 103","address_line_5":"Address Line 5 - 103"}'::json, NULL, 'RG8 7WF', '01632 960651', NULL, '103@company.com'),
    (105, 'Header name 105', NULL, '{"address_line_1":"Address Line 1 - 105","address_line_2":"Address Line 2 - 105","address_line_3":"Address Line 3 - 105","address_line_4":"Address Line 4 - 105","address_line_5":"Address Line 5 - 105"}'::json, NULL, 'BS9 2LW', '01632 960783', NULL, '105@company.com'),
    (106, 'Header name 106', 'Enw pennawd 106', '{"address_line_1":"Address Line 1 - 106","address_line_2":"Address Line 2 - 106","address_line_3":"Address Line 3 - 106","address_line_4":"Address Line 4 - 106","address_line_5":"Address Line 5 - 106"}'::json, '{"address_line_1":"Llinell cyfeiriad 1 - 106","address_line_2":"Llinell cyfeiriad 2 - 106","address_line_3":"Llinell cyfeiriad 3 - 106","address_line_4":"Llinell cyfeiriad 4 - 106","address_line_5":"Llinell cyfeiriad 5 - 106"}'::json, 'LS2 3XU', '01632 960635', NULL, '106@company.com'),
    (107, 'Header name 107', NULL, '{"address_line_1":"Address Line 1 - 107","address_line_2":"Address Line 2 - 107","address_line_3":"Address Line 3 - 107","address_line_4":"Address Line 4 - 107","address_line_5":"Address Line 5 - 107"}'::json, NULL, 'OX7 3WQ', '01632 960833', NULL, '107@company.com'),
    (109, 'Header name 109', NULL, '{"address_line_1":"Address Line 1 - 109","address_line_2":"Address Line 2 - 109","address_line_3":"Address Line 3 - 109","address_line_4":"Address Line 4 - 109","address_line_5":"Address Line 5 - 109"}'::json, NULL, 'CB3 7US', '01632 960148', NULL, '109@company.com'),
    (110, 'Header name 110', NULL, '{"address_line_1":"Address Line 1 - 110","address_line_2":"Address Line 2 - 110","address_line_3":"Address Line 3 - 110","address_line_4":"Address Line 4 - 110","address_line_5":"Address Line 5 - 110"}'::json, NULL, 'M7 4EE', '01632 960790', NULL, '110@company.com'),
    (112, 'Header name 112', NULL, '{"address_line_1":"Address Line 1 - 112","address_line_2":"Address Line 2 - 112","address_line_3":"Address Line 3 - 112","address_line_4":"Address Line 4 - 112","address_line_5":"Address Line 5 - 112"}'::json, NULL, 'LS6 2DP', '01632 960787', NULL, '112@company.com'),
    (113, 'Header name 113', NULL, '{"address_line_1":"Address Line 1 - 113","address_line_2":"Address Line 2 - 113","address_line_3":"Address Line 3 - 113","address_line_4":"Address Line 4 - 113","address_line_5":"Address Line 5 - 113"}'::json, NULL, 'M3 9GR', '01632 960893', NULL, '113@company.com'),
    (116, 'Header name 116', NULL, '{"address_line_1":"Address Line 1 - 116","address_line_2":"Address Line 2 - 116","address_line_3":"Address Line 3 - 116","address_line_4":"Address Line 4 - 116","address_line_5":"Address Line 5 - 116"}'::json, NULL, 'BS4 9WD', '01632 960412', NULL, '116@company.com'),
    (119, 'Header name 119', NULL, '{"address_line_1":"Address Line 1 - 119","address_line_2":"Address Line 2 - 119","address_line_3":"Address Line 3 - 119","address_line_4":"Address Line 4 - 119","address_line_5":"Address Line 5 - 119"}'::json, NULL, 'BS8 3RJ', '01632 960811', NULL, '119@company.com'),
    (124, 'Header name 124', NULL, '{"address_line_1":"Address Line 1 - 124","address_line_2":"Address Line 2 - 124","address_line_3":"Address Line 3 - 124","address_line_4":"Address Line 4 - 124","address_line_5":"Address Line 5 - 124"}'::json, NULL, 'GL7 3DT', '01632 960911', NULL, '124@company.com'),
    (125, 'Header name 125', NULL, '{"address_line_1":"Address Line 1 - 125","address_line_2":"Address Line 2 - 125","address_line_3":"Address Line 3 - 125","address_line_4":"Address Line 4 - 125","address_line_5":"Address Line 5 - 125"}'::json, NULL, 'OX4 2XL', '01632 960046', NULL, '125@company.com'),
    (126, 'Header name 126', NULL, '{"address_line_1":"Address Line 1 - 126","address_line_2":"Address Line 2 - 126","address_line_3":"Address Line 3 - 126","address_line_4":"Address Line 4 - 126","address_line_5":"Address Line 5 - 126"}'::json, NULL, 'RG8 8YR', '01632 960737', NULL, '126@company.com'),
    (128, 'Header name 128', NULL, '{"address_line_1":"Address Line 1 - 128","address_line_2":"Address Line 2 - 128","address_line_3":"Address Line 3 - 128","address_line_4":"Address Line 4 - 128","address_line_5":"Address Line 5 - 128"}'::json, NULL, 'L6 4QD', '01632 960377', NULL, '128@company.com'),
    (129, 'Header name 129', NULL, '{"address_line_1":"Address Line 1 - 129","address_line_2":"Address Line 2 - 129","address_line_3":"Address Line 3 - 129","address_line_4":"Address Line 4 - 129","address_line_5":"Address Line 5 - 129"}'::json, NULL, 'EH9 6TT', '01632 960073', NULL, '129@company.com'),
    (130, 'Header name 130', NULL, '{"address_line_1":"Address Line 1 - 130","address_line_2":"Address Line 2 - 130","address_line_3":"Address Line 3 - 130","address_line_4":"Address Line 4 - 130","address_line_5":"Address Line 5 - 130"}'::json, NULL, 'RG5 9ZS', '01632 960341', NULL, '130@company.com'),
    (135, 'Header name 135', NULL, '{"address_line_1":"Address Line 1 - 135","address_line_2":"Address Line 2 - 135","address_line_3":"Address Line 3 - 135","address_line_4":"Address Line 4 - 135","address_line_5":"Address Line 5 - 135"}'::json, NULL, 'B6 0YQ', '01632 960743', NULL, '135@company.com'),
    (138, 'Header name 138', NULL, '{"address_line_1":"Address Line 1 - 138","address_line_2":"Address Line 2 - 138","address_line_3":"Address Line 3 - 138","address_line_4":"Address Line 4 - 138","address_line_5":"Address Line 5 - 138"}'::json, NULL, 'GL4 3UE', '01632 960967', NULL, '138@company.com'),
    (139, 'Header name 139', NULL, '{"address_line_1":"Address Line 1 - 139","address_line_2":"Address Line 2 - 139","address_line_3":"Address Line 3 - 139","address_line_4":"Address Line 4 - 139","address_line_5":"Address Line 5 - 139"}'::json, NULL, 'CB7 0LA', '01632 960211', NULL, '139@company.com')
ON CONFLICT (business_unit_id) DO UPDATE
SET name_en = EXCLUDED.name_en,
    name_cy = EXCLUDED.name_cy,
    address_en = EXCLUDED.address_en,
    address_cy = EXCLUDED.address_cy,
    postcode = EXCLUDED.postcode,
    telephone_1 = EXCLUDED.telephone_1,
    telephone_2 = EXCLUDED.telephone_2,
    email_address = EXCLUDED.email_address;
