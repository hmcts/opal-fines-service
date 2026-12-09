/**
* OPAL Program
*
* MODULE      : add_permission_download_documents.sql
*
* DESCRIPTION : Add the Download Documents permission.
*
* VERSION HISTORY:
*
* Date          Author         Version     Nature of Change
* ----------    -----------    --------    ----------------------------------------------------------------------------
* 09/12/2026    TT             1.0         PO-11952 - New permission Download Documents.
*
**/

ALTER TYPE t_permissions_enum
    ADD VALUE IF NOT EXISTS 'DOWNLOAD_DOCUMENTS';
