/**
* OPAL Program
*
* MODULE      : insert_into_enforcements_entity_graph.sql
*
* DESCRIPTION : Inserts targeted enforcement entity graph test data for repository integration tests.
*
* VERSION HISTORY:
*
* Date        Author      Version  Nature of Change
* ----------  ----------  -------  -------------------------------------------------------------
* 16/04/2026  S WILLIAMS  1.0      PO-2883: Add enforcement data to verify lazy loading and named entity graph fetch behaviour.
* 10/08/2026  TMc         2.0      PO-6322 Included values for business_units.business_unit_code as it is now a NOT NULL field.
*
*/

INSERT INTO business_units (
    business_unit_id,
    business_unit_name,
    business_unit_code,
    business_unit_type
) VALUES (
    910,
    'Entity Graph BU',
    '0910',
    'Accounting Division'
);

-- The same legacy code in another business unit must not match this account's enforcer.
INSERT INTO business_units (business_unit_id, business_unit_name, business_unit_code, business_unit_type)
VALUES (911, 'Other Entity Graph BU', '0911', 'Accounting Division');

INSERT INTO enforcers_legacy (enforcer_id, business_unit_id, enforcer_code, name)
VALUES (910005, 911, 910, 'Other Business Unit Enforcer');

INSERT INTO local_justice_areas_legacy (
    local_justice_area_id,
    name,
    address_line_1
) VALUES (
    910,
    'Entity Graph LJA',
    '1 Graph Street'
);

INSERT INTO local_justice_areas (local_justice_area_id, name, address_line_1, lja_type)
VALUES (910, 'Entity Graph LJA', '1 Graph Street', 'LJA')
ON CONFLICT (local_justice_area_id) DO NOTHING;

INSERT INTO courts_legacy (
    court_id,
    business_unit_id,
    court_code,
    name,
    local_justice_area_id
) VALUES (
    910004,
    910,
    910,
    'Entity Graph Court',
    910
);

INSERT INTO courts
SELECT * FROM courts_legacy WHERE court_id = 910004
ON CONFLICT (court_id) DO NOTHING;

INSERT INTO enforcers_legacy (
    enforcer_id,
    business_unit_id,
    enforcer_code,
    name
) VALUES (
    910003,
    910,
    910,
    'Entity Graph Enforcer'
);

INSERT INTO enforcers (
    enforcer_code, name, name_cy, address_line_1, address_line_2, address_line_3,
    address_line_1_cy, address_line_2_cy, address_line_3_cy,
    postcode, warrant_reference_sequence, warrant_register_sequence
)
SELECT enforcer_code, name, name_cy, address_line_1, address_line_2, address_line_3,
       address_line_1_cy, address_line_2_cy, address_line_3_cy,
       postcode, warrant_reference_sequence, warrant_register_sequence
FROM enforcers_legacy WHERE enforcer_id = 910003
ON CONFLICT (enforcer_code) DO NOTHING;

INSERT INTO results_legacy (
    result_id,
    result_title,
    result_title_cy,
    result_type,
    active,
    imposition,
    imposition_category,
    imposition_allocation_priority,
    imposition_accruing,
    imposition_creditor,
    enforcement,
    enforcement_override,
    further_enforcement_warn,
    further_enforcement_disallow,
    enforcement_hold,
    requires_enforcer,
    generates_hearing,
    generates_warrant,
    collection_order,
    extend_ttp_disallow,
    extend_ttp_preserve_last_enf,
    prevent_payment_card,
    lists_monies,
    manual_enforcement,
    allow_payment_terms,
    requires_employment_data,
    allow_additional_action,
    requires_lja,
    enf_next_permitted_actions,
    result_parameters
) VALUES (
    'ER9100',
    'Entity Graph Result',
    'Entity Graph Result',
    'Result',
    TRUE,
    FALSE,
    NULL,
    NULL,
    FALSE,
    NULL,
    TRUE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    TRUE,
    TRUE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    FALSE,
    NULL,
    NULL
);

INSERT INTO results
SELECT result_id, result_title, result_title_cy, result_type, active, imposition,
       imposition_category::t_imposition_category_enum, imposition_allocation_priority,
       imposition_accruing, imposition_creditor, enforcement, enforcement_override,
       further_enforcement_warn, further_enforcement_disallow, enforcement_hold, requires_enforcer,
       generates_hearing, generates_warrant, collection_order, extend_ttp_disallow,
       extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies, result_parameters,
       allow_payment_terms, requires_employment_data, allow_additional_action,
       enf_next_permitted_actions, requires_lja, manual_enforcement
FROM results_legacy WHERE result_id = 'ER9100'
ON CONFLICT (result_id) DO NOTHING;

INSERT INTO defendant_accounts (
    defendant_account_id,
    version_number,
    business_unit_id,
    account_number,
    amount_paid,
    account_balance,
    amount_imposed,
    allow_writeoffs,
    allow_cheques,
    account_type,
    collection_order,
    payment_card_requested,
    account_status,
    last_enforcement
) VALUES (
    910002,
    0,
    910,
    '910002A',
    0.00,
    -250.00,
    -250.00,
    'N',
    'N',
    'Fine',
    'N',
    'N',
    'L',
    'ER9100'
);

INSERT INTO enforcements (
    enforcement_id,
    defendant_account_id,
    posted_date,
    posted_by,
    result_id,
    reason,
    enforcer_code,
    jail_days,
    warrant_reference,
    case_reference,
    hearing_date,
    hearing_court_id,
    enforcement_account_type,
    posted_by_name,
    result_responses
) VALUES (
    910001,
    910002,
    TIMESTAMP '2026-04-01 09:30:00',
    'entity.graph',
    'ER9100',
    'Entity graph reason',
    910,
    14,
    'WAR-910001',
    'CASE-910001',
    TIMESTAMP '2026-04-15 10:45:00',
    910004,
    'COLL',
    'Entity Graph User',
    '{"param":"value"}'
);
