-- Eventos gravados na mesma transação da mudança que os gerou. Cada um é apagado depois que o Kafka confirma o recebimento.
CREATE TABLE tb_outbox_event
(
    id BIGSERIAL PRIMARY KEY,
    event_id UUID NOT NULL,
    topic VARCHAR(255) NOT NULL,
    event_key VARCHAR(255) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL
);
