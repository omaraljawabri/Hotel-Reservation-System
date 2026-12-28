# ADR 0001: Keycloak como provedor de identidade

- **Status:** aceita
- **Data:** 27/12/2026

## Contexto

O projeto tinha um serviço de autenticação próprio, com cadastro, senha, confirmação de e-mail e emissão de tokens. Todos os serviços compartilhavam o segredo que assinava os tokens, então qualquer um deles podia emitir um token válido.

## Decisão

O Keycloak passa a cuidar dos usuários, e o serviço de autenticação deixa de existir.

- O gateway e os serviços são *resource servers*: validam a assinatura, o emissor e a audiência do token com a chave pública
- Cada serviço valida o token por conta própria, sem confiar que a requisição passou pelo gateway
- Nas chamadas entre serviços, cada um tem a sua credencial (`client_credentials`)
- O realm fica versionado em `infra/keycloak` e é importado na primeira vez que o Keycloak inicia

## Alternativas

| Alternativa | Por que não |
|---|---|
| Manter o serviço próprio e corrigir os problemas | Cadastro, recuperação de senha e assinatura de tokens são problemas resolvidos, e um erro neles compromete o sistema inteiro |
| Spring Authorization Server | Resolve os tokens, mas o cadastro, as telas e os e-mails continuariam sendo código do projeto |

## Consequências

- Nenhum serviço guarda senha nem pode emitir token
- O Keycloak e o seu banco são mais dois contêineres para manter
- O realm só é importado na primeira vez. Uma mudança posterior precisa ser aplicada em quem já o tem
