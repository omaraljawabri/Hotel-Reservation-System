-- Pagamento que confirmou a reserva. Fica vazio nas reservas confirmadas antes de o pagamento ser feito por eventos.
ALTER TABLE tb_reservation ADD COLUMN payment_id BIGINT;
