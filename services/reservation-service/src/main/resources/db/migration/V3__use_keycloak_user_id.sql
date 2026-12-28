-- Os usuários passaram para o Keycloak, que os identifica por UUID. As reservas antigas recebem um UUID derivado do id numérico.
ALTER TABLE tb_reservation
    ALTER COLUMN user_id TYPE UUID USING md5('hotel-reservation-user-' || user_id)::uuid,
    ADD COLUMN guest_first_name VARCHAR(255),
    ADD COLUMN guest_last_name VARCHAR(255),
    ADD COLUMN guest_email VARCHAR(255);

CREATE INDEX idx_reservation_user_id ON tb_reservation (user_id);
