-- Synthetic header fixture for CreditorDocumentElementsMappingServiceIntegrationTest.
-- The test transaction rolls back both inserts after the test.
INSERT INTO business_units
(business_unit_id, business_unit_name, business_unit_code, business_unit_type, welsh_language)
VALUES (971, 'Header Test Unit', 'HDT', 'Area', true);

INSERT INTO document_headers
(business_unit_id, name_en, name_cy, address_en, address_cy, postcode, telephone, email_address)
VALUES (971, 'Header Test Unit', 'Uned Prawf Pennawd',
        '{"address_line_1":"English line 1",
          "address_line_2":"English line 2",
          "address_line_3":"English line 3",
          "address_line_4":"English line 4",
          "address_line_5":"English line 5"}',
        '{"address_line_1":"Welsh line 1",
          "address_line_2":"Welsh line 2",
          "address_line_3":"Welsh line 3",
          "address_line_4":"Welsh line 4",
          "address_line_5":"Welsh line 5"}',
        'TE1 1ST', '01632 960000', 'header-test@example.invalid');
