-- Mesma conversão feita no reservation-service, para que os pagamentos antigos continuem com o dono da reserva.
ALTER TABLE tb_payment
    ALTER COLUMN user_id TYPE UUID USING md5('hotel-reservation-user-' || user_id)::uuid;
