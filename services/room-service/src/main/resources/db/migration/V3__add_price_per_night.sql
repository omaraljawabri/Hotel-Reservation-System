-- Os quartos que já existem recebem um preço inicial de acordo com o tipo, que pode ser ajustado pela API.
ALTER TABLE tb_room
    ADD COLUMN price_per_night NUMERIC(10, 2),
    ADD COLUMN currency VARCHAR(3);

UPDATE tb_room
SET currency = 'BRL',
    price_per_night = CASE type
        WHEN 'SINGLE' THEN 150.00
        WHEN 'DOUBLE' THEN 220.00
        WHEN 'TWIN' THEN 220.00
        WHEN 'FAMILY' THEN 350.00
        WHEN 'DELUXE' THEN 450.00
        ELSE 600.00
    END;

ALTER TABLE tb_room
    ALTER COLUMN price_per_night SET NOT NULL,
    ALTER COLUMN currency SET NOT NULL,
    ADD CONSTRAINT ck_room_price_per_night CHECK (price_per_night > 0);
