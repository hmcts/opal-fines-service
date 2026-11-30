-- PO-10322: fixtures for VpfpoCreateDraftAccountConsumerIntegrationTest.
-- Run delete_from_vpfpo_draft_account_queue.sql before reseeding and after each test.
-- These business units and reference IDs belong exclusively to this fixture.
--
-- LJA     BU      Enforcing court ID   Scenario
-- 31801   31901   991032220001         Valid chain; another court in the BU must not be selected.
-- 31802   31902   991032220003         Valid unrelated chain with the same court_code in another BU.
-- 31803   --      --                   No LJA-to-BU configuration.
-- 31804   31904   --                   No BU-to-enforcing-court configuration.
-- 31805   31905   --                   Configured court_code has no matching court in the BU.
-- 31899   --      --                   Unseeded LJA for the unknown-LJA scenario.
--
-- Source references:
-- VPFPO / 991032240001: existing duplicate.
-- CPP   / 991032240002: same reference with VPFPO must still be accepted.
-- VPFPO / 991032240010: new registration, also suitable for concurrent-delivery tests.
-- Use business_unit_id=31801 in queue JSON; the consumer must resolve it to BU 31901.

INSERT INTO business_units (
    business_unit_id, business_unit_name, business_unit_code, business_unit_type,
    account_number_prefix, opal_domain, welsh_language
)
VALUES
    (31901, 'VPFPO IT Main BU', 'VQ01', 'Area', 'V1', 'Fines', FALSE),
    (31902, 'VPFPO IT Other BU', 'VQ02', 'Area', 'V2', 'Fines', FALSE),
    (31903, 'VPFPO IT No LJA Link', 'VQ03', 'Area', 'V3', 'Fines', FALSE),
    (31904, 'VPFPO IT No Court Link', 'VQ04', 'Area', 'V4', 'Fines', FALSE),
    (31905, 'VPFPO IT Missing Court', 'VQ05', 'Area', 'V5', 'Fines', FALSE);

INSERT INTO local_justice_areas (local_justice_area_id, name, address_line_1, lja_type)
VALUES
    (31801, 'VPFPO IT Main LJA', '1 Example Street', 'LJA'),
    (31802, 'VPFPO IT Other LJA', '2 Example Street', 'LJA'),
    (31803, 'VPFPO IT Unmapped LJA', '3 Example Street', 'LJA'),
    (31804, 'VPFPO IT No Court Link LJA', '4 Example Street', 'LJA'),
    (31805, 'VPFPO IT Missing Court LJA', '5 Example Street', 'LJA');

INSERT INTO courts (court_id, business_unit_id, court_code, name, local_justice_area_id, court_type)
VALUES
    (991032220001, 31901, 31001, 'VPFPO IT Enforcing Court', 31801, 'MC'),
    (991032220002, 31901, 31002, 'VPFPO IT Other Court', 31801, 'MC'),
    (991032220003, 31902, 31001, 'VPFPO IT Other BU Court', 31802, 'MC'),
    (991032220004, 31903, 31001, 'VPFPO IT No LJA Link Court', 31803, 'MC'),
    (991032220005, 31904, 31001, 'VPFPO IT No Court Link Court', 31804, 'MC'),
    (991032220006, 31905, 31001, 'VPFPO IT Wrong Court Code', 31805, 'MC');

-- The mapping view uses courts; draft-account reference validation uses courts_legacy.
INSERT INTO courts_legacy (court_id, business_unit_id, court_code, name, local_justice_area_id, court_type)
SELECT court_id, business_unit_id, court_code, name, local_justice_area_id, court_type
FROM courts
WHERE court_id IN (991032220001, 991032220002, 991032220003, 991032220004, 991032220005, 991032220006);

-- item_value for BUSINESS_UNIT_ENFORCING_COURT is the court_code, not the court_id.
INSERT INTO configuration_items (configuration_item_id, item_name, business_unit_id, item_value)
VALUES
    (991032210001, 'BUSINESS_UNIT_LJA', 31901, '31801'),
    (991032210002, 'BUSINESS_UNIT_ENFORCING_COURT', 31901, '31001'),
    (991032210003, 'BUSINESS_UNIT_LJA', 31902, '31802'),
    (991032210004, 'BUSINESS_UNIT_ENFORCING_COURT', 31902, '31001'),
    (991032210005, 'BUSINESS_UNIT_ENFORCING_COURT', 31903, '31001'),
    (991032210006, 'BUSINESS_UNIT_LJA', 31904, '31804'),
    (991032210007, 'BUSINESS_UNIT_LJA', 31905, '31805'),
    (991032210008, 'BUSINESS_UNIT_ENFORCING_COURT', 31905, '31009');

-- Fixed Penalty + originator_type=FP resolves the originator through prosecutors.
-- Queue account JSON should use originator_id=31810 and this exact originator_name.
INSERT INTO prosecutors_legacy (prosecutor_id, name, prosecutor_code, address_line_1)
VALUES (31810, 'VPFPO IT CTO', 'VQCT', '10 Example Street');

-- Global offence, available to either valid fixture BU.
INSERT INTO offences_legacy (offence_id, cjs_code, offence_title, date_used_from)
VALUES (10322001, 'VQ10322001', 'VPFPO IT Fixed Penalty Offence', TIMESTAMP '2020-01-01 00:00:00');

-- Reuses the canonical Fines imposition category installed by Flyway.
INSERT INTO results_legacy (
    result_id, result_title, result_title_cy, result_type, active, imposition, imposition_category,
    imposition_allocation_priority, imposition_accruing, imposition_creditor, enforcement,
    enforcement_override, further_enforcement_warn, further_enforcement_disallow, enforcement_hold,
    requires_enforcer, generates_hearing, generates_warrant, collection_order, extend_ttp_disallow,
    extend_ttp_preserve_last_enf, prevent_payment_card, lists_monies, manual_enforcement
)
VALUES (
    'VPFPI', 'VPFPO IT Fixed Penalty', 'VPFPO IT Fixed Penalty', 'Result', TRUE, TRUE, 'Fines',
    1, FALSE, 'CF', FALSE,
    FALSE, FALSE, FALSE, FALSE,
    FALSE, FALSE, FALSE, FALSE, FALSE,
    FALSE, FALSE, FALSE, FALSE
);

-- The CF result requires a Central Fund creditor account for the resolved BU.
INSERT INTO creditor_accounts (
    creditor_account_id, business_unit_id, account_number, creditor_account_type,
    prosecution_service, repayment, hold_payout, pay_by_bacs, version_number
)
VALUES
    (991032250001, 31901, 'VPFPOITCF01', 'CF', FALSE, FALSE, FALSE, FALSE, 0),
    (991032250002, 31902, 'VPFPOITCF02', 'CF', FALSE, FALSE, FALSE, FALSE, 0);

WITH draft_data AS (
    SELECT
        '{
          "account_type": "Fixed Penalty",
          "defendant_type": "Adult",
          "originator_name": "VPFPO IT CTO",
          "originator_id": 31810,
          "originator_type": "FP",
          "prosecutor_case_reference": "VPFPO-IT-001",
          "enforcement_court_id": 991032220001,
          "payment_card_request": false,
          "account_sentence_date": "2026-11-01",
          "defendant": {
            "company_flag": false,
            "forenames": "Alex",
            "surname": "Example",
            "dob": "1980-01-02",
            "address_line_1": "1 Example Street",
            "post_code": "AB1 2CD"
          },
          "offences": [{
            "date_of_sentence": "2026-11-01",
            "offence_id": 10322001,
            "impositions": [{"result_id": "VPFPI", "amount_imposed": 120.50, "amount_paid": 0}]
          }],
          "fp_ticket_detail": {"notice_number": "VPFPO-IT-001", "place_of_offence": "Example Road"},
          "payment_terms": {"payment_terms_type_code": "B"}
        }'::json AS account,
        '{
          "defendant_name": "Example, Alex",
          "date_of_birth": "1980-01-02",
          "created_date": "2026-11-27T09:00:00Z",
          "account_type": "Fixed Penalty",
          "submitted_by": "VPFPO_IT",
          "submitted_by_name": "VPFPO Integration Test",
          "business_unit_name": "VPFPO IT Main BU"
        }'::json AS account_snapshot
)
INSERT INTO draft_accounts (
    draft_account_id, business_unit_id, created_date, submitted_by, submitted_by_name,
    account, account_type, account_snapshot, account_status, account_status_date,
    timeline_data, version_number, source, source_reference
)
SELECT
    existing.draft_account_id, 31901, TIMESTAMP '2026-11-27 09:00:00', 'VPFPO_IT', 'VPFPO Integration Test',
    draft_data.account, 'Fixed Penalty', draft_data.account_snapshot, 'SUBMITTED',
    TIMESTAMP '2026-11-27 09:00:00', '[]'::json, 0, existing.source::t_dra_source_enum, existing.source_reference
FROM (VALUES
    (991032230001::bigint, 'VPFPO', 991032240001::bigint),
    (991032230002::bigint, 'CPP', 991032240002::bigint)
) AS existing(draft_account_id, source, source_reference)
CROSS JOIN draft_data;
