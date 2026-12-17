/**
* OPAL Program
*
* MODULE      : insert_nle_test_documents
*
* DESCRIPTION : Upsert the creditor and debtor Docmosis test templates for NLE
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 04/12/2026    TT             1.0         PO-11359 - Upsert 2 test records for NLE
*
**/

-- Use ENFORCEMENT_ORDER for TEST_CRED and ENFORCEMENT_NOTICE for TEST_DEBT, with COLLECTION_ORDER for both.
-- Element arrays follow the Creditor object index and Debtor object index in the Data Dictionary confluence page.

INSERT INTO documents (
    document_id,
    document_name,
    document_type,
    supported_file_types,
    document_subject,
    document_language,
    template_name,
    document_elements,
    document_parameters,
    document_category,
    document_group
)
VALUES
        (
            'TEST_CRED',
            'Test Creditor Docmosis Template',
            'ORDERS_AND_NOTICES'::t_document_type_enum,
            ARRAY['PDF']::r_supported_file_type_enum[],
            'CREDITOR'::t_document_subject_enum,
            'EN'::t_language_enum,
            'CR-OPL-GRS-ENG-O&N_CREDITOR-v1.docx',
            ARRAY[
                'HEADER',
                'ACCOUNT',
                'DEBTOR',
                'IMPOSITIONS',
                'DOCUMENT',
                'HISTORY_ITEMS'
            ]::t_document_element_enum[],
            NULL,
            'ENFORCEMENT_ORDER'::t_document_category_enum,
            'COLLECTION_ORDER'::t_document_group_enum
        ),
        (
            'TEST_DEBT',
            'Test Debtor Docmosis Template',
            'ORDERS_AND_NOTICES'::t_document_type_enum,
            ARRAY['PDF']::r_supported_file_type_enum[],
            'DEBTOR'::t_document_subject_enum,
            'EN'::t_language_enum,
            'CR-OPL-GRS-ENG-O&N_DEBTOR-v1.docx',
            ARRAY[
                'HEADER',
                'ENFORCEMENT',
                'ACCOUNT',
                'DEBTOR',
                'IMPOSITIONS',
                'FIXED_PENALTY_OFFENCES',
                'DOCUMENT',
                'DOCUMENT_PARAMETERS_VALUES',
                'COURT',
                'PAYMENT_TERMS',
                'RESULT_RESPONSES',
                'PREVIOUS_ACCOUNT',
                'SENDING_ORGANISATION',
                'IMPOSITIONS_TOTALS',
                'PARENT_GUARDIAN',
                'HISTORY_ITEMS'
            ]::t_document_element_enum[],
            NULL,
            'ENFORCEMENT_NOTICE'::t_document_category_enum,
            'COLLECTION_ORDER'::t_document_group_enum
        )
ON CONFLICT (document_id) DO UPDATE SET
    document_name = EXCLUDED.document_name,
    document_type = EXCLUDED.document_type,
    supported_file_types = EXCLUDED.supported_file_types,
    document_subject = EXCLUDED.document_subject,
    document_language = EXCLUDED.document_language,
    template_name = EXCLUDED.template_name,
    document_elements = EXCLUDED.document_elements,
    document_parameters = EXCLUDED.document_parameters,
    document_category = EXCLUDED.document_category,
    document_group = EXCLUDED.document_group;
