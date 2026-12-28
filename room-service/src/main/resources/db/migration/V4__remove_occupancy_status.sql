-- A ocupação depende das datas e passou para o reservation-service. O quarto só informa se está em operação.
UPDATE tb_room SET status = 'AVAILABLE' WHERE status IN ('OCCUPIED', 'RESERVED');
