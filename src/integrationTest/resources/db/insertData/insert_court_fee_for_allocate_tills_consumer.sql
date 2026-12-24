INSERT INTO court_fees (court_fee_id, business_unit_id, court_fee_code, description, amount, stats_code)
VALUES (9999003432001,
        9432,
        'CF3432',
        'Allocation test fee',
        10.00,
        'CF3432');

UPDATE payments_in
SET destination_type = 'C',
    allocation_type = 'CF',
    additional_information = '{"court_fee_id":9999003432001,"number_of_items":1}'
WHERE payment_in_id = 9999003432001;
