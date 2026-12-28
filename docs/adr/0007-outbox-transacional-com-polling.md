# ADR 0007: Outbox transacional com polling

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

Gravar no banco e publicar no Kafka são duas operações. Se o serviço parar entre elas, a mudança existe e o evento não, ou o contrário.

## Decisão

O evento é gravado em uma tabela do próprio serviço, na mesma transação da mudança. Uma tarefa lê a tabela a cada 500 ms, envia ao Kafka e apaga o que foi confirmado.

- A chave da mensagem é o id da reserva, o que mantém a ordem dos eventos dela
- O envio para na primeira falha e recomeça do mesmo ponto na leitura seguinte

## Alternativas

| Alternativa | Por que não |
|---|---|
| Publicar direto no Kafka | Perde eventos quando o Kafka ou o serviço para no momento errado |
| Captura de mudanças do banco (Debezium) | Tem atraso menor e não consulta o banco, mas exige mais um componente. Algumas centenas de milissegundos são aceitáveis aqui |
| Spring Modulith | Já traz um registro de eventos, mas esconderia o padrão que este projeto quer mostrar |

## Consequências

- Um evento só existe se a mudança foi gravada, e não se perde com o Kafka fora do ar
- O mesmo evento pode ser enviado duas vezes, então os consumidores precisam aceitar repetição
- Cada evento espera pela próxima leitura da tabela
