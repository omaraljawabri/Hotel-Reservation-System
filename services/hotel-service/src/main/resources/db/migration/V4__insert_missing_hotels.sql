INSERT INTO tb_hotel (id, name, description, address, country, state, city, postal_code, status, category)
VALUES
(11, 'Lakeside Lodge', 'Rooms with a view of the lake', '808 Lake Shore Road', 'Brazil', 'Rio Grande do Sul', 'Gramado', '95670-000', 'ACTIVE', 'FOUR_STAR'),
(15, 'Station Hotel', 'Next to the central station', '909 Station Square', 'Portugal', 'Porto', 'Porto', '4000-069', 'ACTIVE', 'TWO_STAR')
ON CONFLICT (id) DO NOTHING;

SELECT setval('tb_hotel_id_seq', GREATEST((SELECT MAX(id) FROM tb_hotel), (SELECT last_value FROM tb_hotel_id_seq)));
