# ADR 0010: CORS somente no gateway

- **Status:** aceita
- **Data:** 28/12/2026

## Contexto

Os quatro serviços de negócio aceitavam requisições de navegador vindas de qualquer origem. A regra não servia para nada: o navegador só chega aos serviços pelo gateway, que recusava a verificação prévia (*preflight*) por não ter token.

## Decisão

O gateway é o único lugar com regras de CORS, e os serviços não têm nenhuma.

O endereço público do próprio gateway (`APP_BASE_URL`) é sempre aceito. As outras origens ficam em `CORS_ALLOWED_ORIGINS`, e o padrão é nenhuma.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Manter a regra em cada serviço | São quatro cópias da mesma regra, em lugares que o navegador não alcança |
| Permitir qualquer origem no gateway | Qualquer site aberto pelo usuário poderia chamar a API |

## Consequências

- Um frontend em outro endereço precisa ser incluído em `CORS_ALLOWED_ORIGINS`
- O Swagger continua funcionando, porque é servido pelo próprio gateway
