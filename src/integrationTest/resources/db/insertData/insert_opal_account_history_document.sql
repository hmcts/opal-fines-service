INSERT INTO document_instances (document_instance_id, document_id, business_unit_id, requested_at,
                                requested_by, requested_by_name,
                                associated_record_type, associated_record_id, status, template_name
) VALUES (
    26220001, 'ABD', 78, TIMESTAMP '2026-01-06 09:00:00', 'hist-doc-user',
    'some-name', 'defendant_accounts', '262200', 'New', 'some-template'
) ON CONFLICT (document_instance_id) DO NOTHING;
