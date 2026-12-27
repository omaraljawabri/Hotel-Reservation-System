# Etapa 1: Ambiente

Data: 2026-12-27 · Status: aprovado · [Roadmap](2026-12-27-evolucao-roadmap.md)

## Intenção

Fazer o projeto voltar a subir, tirar segredos e endereços do código e criar um teste de ponta a ponta que proteja as próximas etapas.

**Metas**
- Clonar, copiar `.env.example` e subir tudo com um comando, tendo só Docker.
- Nenhum segredo em arquivo versionado, exceto valores de desenvolvimento no `.env.example`.
- Cada valor de configuração definido em um único lugar.

**Fora do escopo**
- Atualizar Spring, criar POM pai, CI ou Actuator (etapa 2).
- Corrigir falhas de segurança (3), trocar o Feign (4) ou mudar a regra de reserva (5).
- Melhorar o `authentication-service` além do necessário, pois ele sai na etapa 3.

## Abordagens para as imagens

| | Como | Contrapartida |
|---|---|---|
| **1 (proposta)** | `Dockerfile` multi-stage único, com build pelo compose | Um comando, só Docker, imagem sempre igual ao código. Primeiro build mais lento |
| 2 | Jib gerando imagens locais | Reaproveita o que existe, mas exige JDK e um passo extra |
| 3 | Continuar baixando do Docker Hub | Mais rápido, mas a imagem pode não corresponder ao código |

O Jib fica como está, só para publicação. A etapa 2 decide seu destino junto com a CI.

## Estrutura

```
.env.example            versionado, valores de desenvolvimento
.env                    ignorado pelo git
Dockerfile              único, recebe SERVICE como argumento
.dockerignore
docker-compose.infra.yml      Postgres x5, MongoDB, Kafka, MailDev
docker-compose.yml            inclui a infra e adiciona os 9 serviços
scripts/smoke-test.sh
```

`docker-compose-db.yml` e `docker-compose-services.yml` são removidos.

- Tudo em containers: `docker compose up -d --build`
- Só a infra, para rodar serviços pela IDE: `docker compose -f docker-compose.infra.yml up -d`

## Configuração

O Config Server é a única fonte de configuração da aplicação. Ele repassa `${VAR}` sem resolver (testado), e cada serviço resolve com seu próprio ambiente. Assim, cada container recebe só os segredos que usa.

- **Segredos não têm valor padrão.** No compose usam `${VAR:?}`, que interrompe a subida e informa o nome da variável.
- **Endereços têm padrão `localhost`**, para funcionar pela IDE. O compose os substitui pelos nomes dos containers.
- **Rotas do gateway e do Swagger** saem do compose e ficam só no Config Server.
- **Swagger:** as URLs passam a usar `localhost`. As do compose atual usam nomes de containers, que o navegador não resolve.
- **Config Server obrigatório nos containers:** o compose ativa `spring.cloud.config.fail-fast`. Os `application.yml` mantêm `optional:` até a etapa 2, para não quebrar os testes atuais.
- **Fora do Docker, o `.env` é lido pelo Spring** com `optional:file:.env[.properties]`, como nos outros projetos do autor. Não é preciso exportar variáveis.
- **E-mail:** saem o usuário e a senha fixos do SMTP, que o MailDev não exige.

| Variável | Tipo | Usada por |
|---|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | segredo | bancos e os 5 serviços com Postgres |
| `MONGO_USERNAME`, `MONGO_PASSWORD` | segredo | MongoDB, `notification-service` |
| `AUTH_TOKEN_SECRET` | segredo | gateway e os serviços que validam token |
| `SYSTEM_TOKEN_EMAIL`, `SYSTEM_TOKEN_PASSWORD` | segredo | reservation, payment, room |
| `APP_BASE_URL` | endereço | links de e-mail do `authentication-service` |
| `MAIL_FROM` | valor | `notification-service` |
| `GATEWAY_URL` | endereço | clientes Feign |
| `CONFIG_SERVER_URL`, `EUREKA_URL`, `KAFKA_BOOTSTRAP_SERVERS`, `DB_HOST`, `DB_PORT`, `MONGO_HOST`, `MAIL_HOST` | endereço | definidas no compose, fora do `.env` |

O segredo JWT atual está no histórico do git. Ele é **trocado**, não apagado do histórico: reescrever o histórico quebraria clones e não desfaz a exposição.

## Mudanças no código Java

Só extração de valores fixos, sem mudar comportamento:

- 12 URLs em clientes Feign passam a usar `${hotel-reservation.gateway.url}`.
- 2 links de e-mail (`UserService`, `ChangePasswordService`) passam a usar `${hotel-reservation.base-url}`.
- O remetente em `EmailService` passa a usar `${hotel-reservation.mail.from}`.

## Infraestrutura

| Item | Versão | Observação |
|---|---|---|
| PostgreSQL | `17.12-alpine` | Escolha conservadora para o Flyway 10.20 do projeto; mantém o caminho de volume atual. A compatibilidade é confirmada pelo teste de fumaça |
| Kafka | `apache/kafka:4.3.2` | KRaft com um nó; o Zookeeper sai |
| MongoDB | `8.0.40` | Volume corrigido de `/data` para `/data/db`, onde os dados ficam |
| MailDev | `2.2.1` | Mantém a linha 2.x |

- **Kafka com dois listeners:** um para containers e outro para `localhost`. Hoje só o interno é anunciado, então serviços rodando pela IDE não se conectam.
- **Portas publicadas só em `127.0.0.1`.** Fechar as portas dos serviços fica para a etapa 4.
- **Healthchecks** em toda a infra. O do Config Server passa a pedir uma configuração real, pois hoje aceita até 404.
- **Dependências de subida:** cada serviço espera Config Server, Eureka e sua própria infra, e não mais uma cadeia de outros serviços.
- **Memória:** 512 MB por serviço, com o heap da JVM proporcional. Os limites de CPU saem, pois só atrasam a subida.
- **Eureka:** sai o `EUREKA_INSTANCE_HOSTNAME: discovery-service`, que registrava todos os serviços com o nome errado.

## Teste de fumaça

`scripts/smoke-test.sh`, com `curl` e `jq`, falha no primeiro erro e mostra a resposta recebida:

1. Espera os serviços responderem.
2. Cadastra um usuário, lê o e-mail pela API do MailDev, confirma a conta e faz login.
3. Com a conta de sistema, cria um hotel e um quarto. Assim o teste pode ser repetido.
4. Reserva, paga e confere reserva `CONFIRMED` e quarto `OCCUPIED`.
5. Faz outra reserva em um segundo quarto, cancela e confere `CANCELLED` e quarto `AVAILABLE`.
6. Confere no MailDev os e-mails de reserva, pagamento e cancelamento.

O id do usuário é lido no banco, porque nenhum endpoint o devolve. A etapa 3 elimina isso. O teste não verifica comportamentos que sabemos estar errados.

## Critérios de aceite

- [ ] Em um clone novo, `cp .env.example .env && docker compose up -d --build` deixa todos os containers saudáveis.
- [ ] O teste de fumaça passa duas vezes seguidas.
- [ ] Dados do Postgres e do MongoDB sobrevivem a `docker compose down` seguido de `up`.
- [ ] Sem um segredo no `.env`, a subida para e informa qual falta.
- [ ] Os segredos antigos não aparecem mais nos arquivos versionados.
- [ ] Um serviço roda fora do Docker usando só a infra em containers.
- [ ] O README descreve o novo modo de subir.

## Decisões do implementador

Nomes de âncoras YAML, tempos de healthcheck, cache do Maven no build e organização interna do script.
