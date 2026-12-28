# ADR 0002: Chamadas diretas entre os serviços

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

Um serviço precisa de dados de outro para responder. O pagamento, por exemplo, consulta a reserva, o quarto e o hotel. Essas chamadas usavam o OpenFeign, que hoje só recebe correções, e não tinham proteção para quando o outro serviço não responde.

## Decisão

Os serviços se chamam diretamente por HTTP, sem passar pelo gateway, que fica só como entrada dos clientes.

- Os clientes são interfaces declarativas do próprio Spring (HTTP Service Clients)
- O endereço vem do Eureka, e o Spring Cloud LoadBalancer distribui as chamadas
- Toda chamada tem tempo limite e circuit breaker (Resilience4j). Uma resposta `4xx` não conta como falha
- Sem o serviço de que depende, a resposta é `503`

## Alternativas

| Alternativa | Por que não |
|---|---|
| Passar pelo gateway | Ele viraria ponto único de falha também das chamadas internas e acrescentaria um salto, sem ganho, porque o Eureka já sabe os endereços |
| Continuar com o OpenFeign | Está em manutenção, e o Spring já oferece o equivalente |
| Trocar todas as consultas por eventos | Cada serviço teria uma cópia dos dados dos outros. É complexidade demais para consultas que precisam do valor atual |

## Consequências

- Uma falha no gateway não interrompe as chamadas internas
- Um serviço lento não prende os outros por tempo indeterminado
- As consultas continuam acoplando os serviços: sem o `hotel-service`, não é possível reservar
