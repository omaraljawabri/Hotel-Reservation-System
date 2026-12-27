-- Uma reserva só pode ter um pagamento concluído. Duplicados antigos são mantidos como estão, e a regra vale a partir deles.
DO $$
DECLARE
    last_duplicated_id BIGINT;
BEGIN
    SELECT COALESCE(MAX(last_id), 0) INTO last_duplicated_id
    FROM (SELECT MAX(id) AS last_id
          FROM tb_payment
          WHERE status = 'COMPLETED'
          GROUP BY reservation_id
          HAVING COUNT(*) > 1) duplicated;

    EXECUTE format('CREATE UNIQUE INDEX uk_payment_completed_reservation ON tb_payment (reservation_id)
        WHERE status = ''COMPLETED'' AND id > %s', last_duplicated_id);
END $$;
