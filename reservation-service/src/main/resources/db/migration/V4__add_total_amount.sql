-- O total é calculado na criação da reserva. As reservas antigas não têm preço e ficam sem total.
ALTER TABLE tb_reservation
    ADD COLUMN total_amount NUMERIC(19, 2),
    ADD COLUMN currency VARCHAR(3);
