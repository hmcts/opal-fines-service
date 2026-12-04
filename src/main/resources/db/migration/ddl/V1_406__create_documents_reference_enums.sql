/**
* OPAL Program
*
* MODULE      : create_documents_reference_enums
*
* DESCRIPTION : Create document reference enums
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 03/12/2026    TT             1.0         PO-11359 / PO-11916 - Draft for business review
*
**/
CREATE TYPE t_document_type_enum AS ENUM (
    'ORDERS_AND_NOTICES',
    'STANDARD_LETTER'
);

CREATE TYPE t_document_element_enum AS ENUM (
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
);

CREATE TYPE t_document_subject_enum AS ENUM (
    'CREDITOR',
    'DEBTOR'
);

CREATE TYPE t_document_category_enum AS ENUM (
    'ENFORCEMENT_ORDER',
    'ENFORCEMENT_LETTER',
    'ENFORCEMENT_NOTICE',
    'ENFORCEMENT_WARRANT'
);

CREATE TYPE t_document_group_enum AS ENUM (
    'DEDUCTION_OF_BENEFITS',
    'ATTACHMENT_OF_EARNINGS',
    'CLAMPING_ORDER',
    'TRANSFER_OF_FINES_ORDER',
    'CONSOLIDATION',
    'WARRANT_OF_CONTROL',
    'SUMMONS',
    'UNDATED_BAIL_WARRANT',
    'COMMITTAL_WARRANT_NOTICE',
    'COLLECTION_ORDER',
    'FURTHER_NOTICE',
    'REGISTRATION_FP',
    'REMINDER',
    'FINE_DATABASE',
    'CONDITIONAL_CAUTION',
    'TFO_OUT',
    'GRANT_PAY',
    'STANDARD_LETTER',
    'MEANS_HEARING'
);
