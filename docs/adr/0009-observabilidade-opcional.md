# ADR 0009: Observabilidade opcional com OpenTelemetry

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

Um pagamento passa por seis serviços e pelo Kafka. Pelos logs de cada um, é difícil saber onde uma operação parou ou demorou.

## Decisão

Os serviços geram rastreamento com OpenTelemetry e métricas para o Prometheus. Tempo e Grafana guardam e mostram os dados.

- Esses contêineres ficam em um arquivo separado do Compose, desligado por padrão. Sem eles, os serviços não tentam exportar nada
- O evento da outbox guarda o contexto do rastreamento. Sem isso, o rastreamento terminaria na resposta do pagamento
- O Prometheus encontra os serviços pelo Eureka, sem uma lista fixa
- O Actuator do gateway fica em outra porta, que não é publicada

## Alternativas

| Alternativa | Por que não |
|---|---|
| Sempre ligada | O ambiente passaria a exigir pelo menos 6 GB de memória só para experimentar o projeto |
| Zipkin | Mostra os rastreamentos, mas as métricas ficariam em outra ferramenta. O Grafana reúne os dois |

## Consequências

- Um pagamento pode ser seguido do gateway até o e-mail
- Os logs têm o id do rastreamento mesmo com os contêineres desligados
- Todas as requisições são rastreadas. Com muito tráfego, seria preciso reduzir `TRACING_SAMPLING_PROBABILITY`
