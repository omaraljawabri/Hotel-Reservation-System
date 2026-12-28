-- Pagamentos reembolsados ou recusados, que não podem mais confirmar uma reserva.
-- A confirmação e o reembolso chegam por tópicos diferentes, então a ordem entre eles não é garantida.
CREATE TABLE tb_discarded_payment
(
    payment_id BIGINT PRIMARY KEY,
    reservation_id BIGINT NOT NULL,
    discarded_at TIMESTAMP NOT NULL
);
