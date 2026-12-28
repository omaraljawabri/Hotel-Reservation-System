# ADR 0003: Um banco por serviço

- **Status:** aceita
- **Data:** 17/01/2025, registrada em 28/12/2026

## Contexto

Se dois serviços usam o mesmo banco, a mudança de uma tabela em um pode quebrar o outro, e nenhum deles pode evoluir sozinho.

## Decisão

Cada serviço tem o próprio banco e é o único que o acessa. Os outros só chegam aos dados pela API ou pelos eventos.

Hotel, quarto, reserva e pagamento usam PostgreSQL, com migrações pelo Flyway. As notificações usam MongoDB, porque são documentos gravados uma vez e sem relação entre si.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Um banco compartilhado | Mais simples de operar e com transações entre os dados, mas une os serviços pelo esquema |
| Um servidor com um esquema por serviço | Gasta menos memória, mas uma falha ou manutenção do servidor atinge todos |

## Consequências

- Cada serviço muda o próprio esquema sem combinar com os outros
- Não há chave estrangeira nem transação entre serviços. O que precisa ser consistente entre eles usa eventos ([ADR 0006](0006-confirmacao-do-pagamento-por-eventos.md))
- São mais contêineres e mais memória no ambiente local
