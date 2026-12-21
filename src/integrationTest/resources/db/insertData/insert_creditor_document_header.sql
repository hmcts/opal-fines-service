-- Synthetic header business-unit prerequisite for CreditorDocumentElementsMappingServiceIntegrationTest.
-- The test transaction rolls back the insert after the test.
INSERT INTO business_units
(business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES (971, 'Header Test Unit', 'HDT', 'Area', true);
