# ADR 0008: Permissões no formato recurso:acao

- **Status:** aceita
- **Data:** 28/12/2026

## Contexto

O código perguntava quem era o usuário (`USER`, `ADMIN` ou `SERVICE`). Dar a alguém só uma parte dos acessos do administrador exigia mudar o código, e o papel `SERVICE` deixava qualquer serviço ler tudo.

## Decisão

Cada endpoint exige uma permissão, como `room:create`. O sufixo `-all`, como em `reservation:read-all`, dá acesso ao que é de outros usuários.

- As permissões são papéis do realm do Keycloak. `USER` e `ADMIN` continuam existindo, como grupos de permissões
- `SERVICE` deixa de existir. A conta de cada serviço tem só as permissões que ele usa
- O arquivo do realm é a única fonte. Os testes leem as permissões dele

## Alternativas

| Alternativa | Por que não |
|---|---|
| Manter os papéis no código | Cada combinação nova de acessos exigiria um papel novo e uma nova versão dos serviços |
| Scopes do OAuth 2.0 | Dizem o que uma aplicação pode pedir em nome do usuário, e não o que o usuário pode fazer |

## Consequências

- Um acesso novo é uma configuração do Keycloak
- Um serviço comprometido só alcança o que a sua conta permite
- Uma permissão nova precisa estar no papel e no escopo do cliente. Sem o escopo, ela não chega ao token
- Um Keycloak já existente precisa do script `update-keycloak-permissions.sh`
