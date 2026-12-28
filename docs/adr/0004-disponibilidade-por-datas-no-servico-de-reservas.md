# ADR 0004: Disponibilidade por datas no serviço de reservas

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

O quarto tinha um estado de ocupado ou livre, sem datas. Uma reserva para daqui a um mês bloqueava o quarto desde já, e o estado precisava ser atualizado por outro serviço. Duas requisições ao mesmo tempo podiam reservar o mesmo quarto.

## Decisão

A disponibilidade pertence ao `reservation-service` e é calculada pelas datas das reservas. O quarto só informa se está em operação ou em manutenção.

A garantia fica no banco: uma *exclusion constraint* do PostgreSQL recusa duas reservas não canceladas do mesmo quarto em períodos que se sobrepõem. A saída e a entrada no mesmo dia são permitidas.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Manter a disponibilidade no quarto | As datas são da reserva, e os dois serviços teriam de ficar sincronizados |
| Travar o quarto durante a reserva | Só funciona se todo código que grava reservas lembrar da trava |
| Isolamento serializável | Exige repetir as transações que o banco recusa |

## Consequências

- Não existe reserva dupla, mesmo com requisições simultâneas
- A regra depende de um recurso do PostgreSQL, então trocar de banco exigiria outra solução
- Reservas antigas podiam ter datas sobrepostas. A constraint vale só depois da última com problema, e a aplicação confere as anteriores
