# Decisões de arquitetura

Cada arquivo registra uma decisão: o contexto, o que foi decidido, as alternativas e as consequências.

| ADR | Decisão |
|---|---|
| [0001](0001-keycloak-como-provedor-de-identidade.md) | Keycloak como provedor de identidade |
| [0002](0002-chamadas-diretas-entre-servicos.md) | Chamadas diretas entre os serviços |
| [0003](0003-um-banco-por-servico.md) | Um banco por serviço |
| [0004](0004-disponibilidade-por-datas-no-servico-de-reservas.md) | Disponibilidade por datas no serviço de reservas |
| [0005](0005-preco-calculado-no-servidor.md) | Preço calculado no servidor |
| [0006](0006-confirmacao-do-pagamento-por-eventos.md) | Confirmação do pagamento por eventos |
| [0007](0007-outbox-transacional-com-polling.md) | Outbox transacional com polling |
| [0008](0008-permissoes-no-formato-recurso-acao.md) | Permissões no formato recurso:acao |
| [0009](0009-observabilidade-opcional.md) | Observabilidade opcional com OpenTelemetry |
| [0010](0010-cors-somente-no-gateway.md) | CORS somente no gateway |
| [0011](0011-devolucao-das-mensagens-com-erro.md) | Devolução das mensagens com erro por script |
| [0012](0012-pacotes-organizados-por-camada.md) | Pacotes organizados por camada |

Uma decisão aceita não é reescrita. Se ela mudar, crie uma ADR nova e altere o status da antiga para "substituída pela ADR NNNN".
