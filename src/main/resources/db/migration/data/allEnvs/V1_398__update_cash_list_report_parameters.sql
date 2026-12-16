/**
* OPAL Program
*
* MODULE      : update_cash_list_report_parameters.sql
*
* DESCRIPTION : Update Cash List report parameters to require a positive till ID.
*
* VERSION HISTORY:
*
* Date          Author      Version     Nature of Change
* ----------    -------     --------    ------------------------------------------------------------------------
* 30/11/2026    C Cho       1.0         PO-11701 - Replace till_number with mandatory till_id without a maximum.
*
**/

UPDATE reports
   SET report_parameters = '[{"name":"till_id","prompt":"Till ID","type":"integer","mandatory":true,"min":1}]'::json
 WHERE report_id = 'cash_list';
