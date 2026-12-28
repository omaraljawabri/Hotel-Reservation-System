-- Prazo para pagar a reserva. As pendentes que ainda não começaram ganham um dia a partir da atualização.
ALTER TABLE tb_reservation ADD COLUMN expires_at TIMESTAMP;

UPDATE tb_reservation
SET expires_at = LOCALTIMESTAMP + INTERVAL '1 day'
WHERE status = 'PENDING' AND check_in_date >= CURRENT_DATE;

CREATE INDEX idx_reservation_pending_expires_at ON tb_reservation (expires_at) WHERE status = 'PENDING';
