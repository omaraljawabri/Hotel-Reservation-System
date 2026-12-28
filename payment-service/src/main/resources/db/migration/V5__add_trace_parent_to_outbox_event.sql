-- Liga o envio do evento à requisição que o gerou
ALTER TABLE tb_outbox_event ADD COLUMN trace_parent VARCHAR(55);
