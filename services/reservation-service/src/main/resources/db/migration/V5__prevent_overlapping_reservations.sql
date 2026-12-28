-- Um quarto não pode ter duas reservas no mesmo período. A saída de um hóspede e a entrada do próximo podem ser no mesmo dia.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Reservas antigas sobrepostas ou com datas invertidas são mantidas como estão, e a regra vale a partir delas.
DO $$
DECLARE
    last_invalid_id BIGINT;
BEGIN
    SELECT COALESCE(MAX(id), 0) INTO last_invalid_id
    FROM (SELECT id
          FROM tb_reservation
          WHERE check_out_date <= check_in_date
          UNION ALL
          SELECT older.id
          FROM tb_reservation older
          JOIN tb_reservation newer ON newer.room_id = older.room_id AND newer.id > older.id
              AND newer.check_in_date < older.check_out_date AND newer.check_out_date > older.check_in_date
          WHERE older.status <> 'CANCELLED' AND newer.status <> 'CANCELLED') invalid;

    EXECUTE format('ALTER TABLE tb_reservation
        ADD CONSTRAINT ck_reservation_period CHECK (id <= %1$s OR check_out_date > check_in_date),
        ADD CONSTRAINT ex_reservation_room_period EXCLUDE USING gist
            (room_id WITH =, daterange(check_in_date, check_out_date) WITH &&)
            WHERE (status <> ''CANCELLED'' AND id > %1$s)', last_invalid_id);
END $$;
