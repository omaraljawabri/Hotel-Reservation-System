# ADR 0006: Confirmação do pagamento por eventos

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

Ao pagar, o `payment-service` chamava o `reservation-service` para confirmar a reserva, dentro da própria transação. Se algo falhasse depois dessa chamada, o pagamento era desfeito e a reserva continuava confirmada, sem pagamento.

## Decisão

O pagamento publica um evento, e a reserva é confirmada quando o evento chega.

1. O `payment-service` grava o pagamento, publica a confirmação e responde
2. O `reservation-service` confirma a reserva. Se ela foi cancelada, expirou ou mudou, publica a recusa
3. O `payment-service` reembolsa o pagamento recusado

Uma reserva não paga expira depois de `RESERVATION_EXPIRATION`, e o quarto volta a ficar disponível.

Os consumidores aceitam o mesmo evento mais de uma vez: a mudança só acontece se o estado atual permitir, e cada e-mail fica registrado com o id do evento. A mensagem com erro é tentada de novo por até uma hora e depois vai para o tópico `<tópico>-dlt`.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Continuar com a chamada síncrona | O pagamento falharia sempre que a reserva estivesse fora do ar, e a inconsistência continuaria possível |
| Transação distribuída (2PC) | Prende os dois bancos durante a operação e não é bem suportada pelo Kafka e pelo HTTP |
| Um orquestrador de saga | São só dois participantes. Um componente a mais não se paga |

## Consequências

- Um pagamento gravado sempre chega à reserva, mesmo que o `reservation-service` pare logo depois
- O pagamento ainda consulta a reserva antes de ser gravado, então não é possível começar um com o `reservation-service` fora do ar
- A reserva aparece como confirmada pouco depois da resposta do pagamento, e não junto com ela
- As mensagens nos tópicos `-dlt` precisam de reprocessamento manual
