/**
* OPAL Program
*
* MODULE      : insert_into_result_entity_graph.sql
*
* DESCRIPTION : Inserts targeted result entity graph test data for repository integration tests.
*
* VERSION HISTORY:
*
* Date        Author      Version  Nature of Change
* ----------  ----------  -------  -------------------------------------------------------------
* 27/04/2026  Dat Nguyen       1.0      Add result data to verify lazy loading and named entity graph fetch behaviour.
* 10/08/2026  TMc              2.0      PO-6322 Included values for business_units.business_unit_code as it is now a NOT NULL field.
*
*/

INSERT INTO business_units (
    business_unit_id,
    business_unit_name,
    business_unit_code,
    business_unit_type
) VALUES (
    920,
    'Result Graph BU',
    '0920',
    'Accounting Division'
);

INSERT INTO local_justice_areas_legacy (
    local_justice_area_id,
    name,
    address_line_1
) VALUES (
    920,
    'Result Graph LJA',
    '1 Result Street'
);

INSERT INTO local_justice_areas (local_justice_area_id, name, address_line_1, lja_type)
VALUES (920, 'Result Graph LJA', '1 Result Street', 'LJA')
ON CONFLICT (local_justice_area_id) DO NOTHING;

INSERT INTO courts_legacy (
    court_id,
    business_unit_id,
    court_code,
    name,
    local_justice_area_id
) VALUES (
    920004,
    920,
    920,
    'Result Graph Court',
    920
);

INSERT INTO courts
SELECT * FROM courts_legacy WHERE court_id = 920004
ON CONFLICT (court_id) DO NOTHING;

INSERT INTO enforcers_legacy (
    enforcer_id,
    business_unit_id,
    enforcer_code,
    name
) VALUES (
    920003,
    920,
    920,
    'Result Graph Enforcer'
);

INSERT INTO enforcers (
    enforcer_code, name, name_cy, address_line_1, address_line_2, address_line_3,
    address_line_1_cy, address_line_2_cy, address_line_3_cy,
    postcode, warrant_reference_sequence, warrant_register_sequence
)
SELECT enforcer_code, name, name_cy, address_line_1, address_line_2, address_line_3,
       address_line_1_cy, address_line_2_cy, address_line_3_cy,
       postcode, warrant_reference_sequence, warrant_register_sequence
FROM enforcers_legacy WHERE enforcer_id = 920003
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
    'RG9200',
    'Result Graph Result',
    'Result Graph Result',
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
    'RG9201,RG9202',
    '{"param":"value"}'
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
FROM results_legacy WHERE result_id = 'RG9200'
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
    920002,
    0,
    920,
    '920002A',
    0.00,
    -250.00,
    -250.00,
    'N',
    'N',
    'Fine',
    'N',
    'N',
    'L',
    'RG9200'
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
    920001,
    920002,
    TIMESTAMP '2026-04-01 09:30:00',
    'result.graph',
    'RG9200',
    'Result graph reason',
    920,
    14,
    'WAR-920001',
    'CASE-920001',
    TIMESTAMP '2026-04-15 10:45:00',
    920004,
    'COLL',
    'Result Graph User',
    '{"param":"value"}'
);
