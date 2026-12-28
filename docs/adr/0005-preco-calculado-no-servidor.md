# ADR 0005: Preço calculado no servidor

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

O valor do pagamento vinha na requisição. O cliente podia escolher quanto pagar.

## Decisão

O preço da diária fica no quarto. Ao reservar, o `reservation-service` calcula o total pelas diárias e o grava na reserva. O pagamento usa o valor da reserva, e a requisição não informa valor nenhum.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Receber o valor e conferir | A conferência faria o mesmo cálculo, e o campo só serviria para dar erro |
| Calcular na hora de pagar | Uma mudança de preço alteraria o valor de quem já reservou |

## Consequências

- O cliente não influencia o valor
- Mudar o preço de um quarto não altera as reservas feitas
- As reservas anteriores a esta decisão não têm total e não podem ser pagas. É preciso reservar de novo
