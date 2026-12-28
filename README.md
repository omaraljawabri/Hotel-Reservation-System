# 🏨 Hotel Reservation System

Sistema de reservas de hotel com arquitetura de microsserviços, feito com Java, Spring Cloud e Docker.

## 🍃 Arquitetura

O projeto tem oito serviços, no diretório `services`:

- **config-service**: entrega as configurações de todos os outros serviços
- **discovery-service**: registra os serviços com o Eureka, para que um encontre o endereço do outro
- **gateway-service**: única entrada para os clientes. Valida o token e encaminha cada requisição ao serviço certo, com o Spring Cloud Gateway
- **hotel-service**: cuida dos hotéis
- **room-service**: cuida dos quartos, do preço da diária e de quais estão em operação ou em manutenção
- **reservation-service**: cuida das reservas. Sabe quais quartos estão livres em um período, calcula o total da estadia e não permite duas reservas do mesmo quarto no mesmo período
- **payment-service**: cuida dos pagamentos e dos reembolsos
- **notification-service**: envia os e-mails sobre reservas e pagamentos

### Contexto
Quem usa o sistema e do que ele depende ([fonte](docs/diagrams/c4-contexto.puml)):

![Diagrama C4 de contexto](docs/diagrams/c4-contexto.png)

### Requisições
O caminho de uma requisição entre os serviços ([fonte](docs/diagrams/c4-conteineres-requisicoes.puml)):

![Diagrama C4 de contêineres, com as requisições](docs/diagrams/c4-conteineres-requisicoes.png)

### Eventos
O que os serviços informam uns aos outros pelo Kafka ([fonte](docs/diagrams/c4-conteineres-eventos.puml)):

![Diagrama C4 de contêineres, com os eventos](docs/diagrams/c4-conteineres-eventos.png)

Os diagramas seguem o [modelo C4](https://c4model.com) e são escritos em PlantUML. Depois de alterar um fonte, gere a imagem de novo:

```bash
docker run --rm -i plantuml/plantuml:1.2025.10 -tpng -pipe < docs/diagrams/c4-contexto.puml > docs/diagrams/c4-contexto.png
```

### Decisões de arquitetura
O motivo de cada escolha, com as alternativas descartadas, está nas [ADRs](docs/adr/README.md).

## 🔑 Autenticação e autorização
O Keycloak cuida dos usuários: cadastro, confirmação do e-mail, login e recuperação de senha. O gateway e os serviços só validam os tokens que ele emite.

Cada endpoint exige uma permissão no formato `recurso:acao`, como `room:create` ou `reservation:cancel`. O sufixo `-all`, como em `reservation:read-all`, dá acesso ao que é de outros usuários. As permissões são papéis do realm do Keycloak, agrupados por quem os usa:

- **USER**: papel de todos que se cadastram. Pode fazer, pagar, cancelar e ver somente as próprias reservas
- **ADMIN**: tem todas as permissões. O primeiro é criado com `ADMIN_EMAIL` e `ADMIN_PASSWORD`
- **Serviços**: cada um tem a sua credencial e só as permissões de que precisa para chamar os outros. Por exemplo, só o **payment-service** pode ler as reservas

Para dar um acesso diferente a alguém, altere os papéis no console do Keycloak. Nenhum serviço precisa mudar.

**Para atualizar uma instalação existente**: o Keycloak só importa o realm na primeira vez que inicia. Se o seu foi criado antes dessas permissões, atualize nesta ordem. Os usuários são mantidos.

1. `docker compose build`
2. `./scripts/update-keycloak-permissions.sh`, com o Keycloak no ar. A partir daqui, a versão anterior dos serviços não aceita pagamentos
3. `docker compose up -d`

Uma permissão dada ou retirada depois passa a valer quando o token é renovado, em até 5 minutos.

## 🛢️ Bancos de dados
Cada serviço tem o próprio banco. **hotel-service**, **room-service**, **reservation-service** e **payment-service** usam PostgreSQL, com as migrações feitas pelo Flyway. O **notification-service** usa MongoDB.

## 📡 Comunicação entre os serviços
- **Assíncrona**: os eventos passam pelo Apache Kafka. São usados nos e-mails enviados pelo **notification-service** e nos pagamentos:
  1. O **payment-service** grava o pagamento e publica a confirmação. A resposta não espera pela reserva
  2. O **reservation-service** confirma a reserva. Se ela foi cancelada, expirou ou mudou nesse meio-tempo, o pagamento é recusado
  3. O **payment-service** reembolsa o pagamento recusado
- **Síncrona**: quando a resposta é necessária na hora, os serviços se chamam diretamente por HTTP, com os HTTP Service Clients do Spring. O endereço vem do Eureka, e o Spring Cloud LoadBalancer distribui as chamadas

Os eventos são gravados no banco do serviço, na mesma transação da mudança (outbox transacional), e enviados ao Kafka depois. Eles não se perdem quando o Kafka está fora do ar, e um evento consumido duas vezes não tem efeito na segunda. A mensagem que não pode ser processada vai para o tópico `<tópico>-dlt`, onde fica guardada por pelo menos 7 dias. Depois de corrigir a causa do erro, devolva-a ao tópico original:

- `./scripts/reprocess-dlt.sh` mostra as mensagens pendentes e o motivo de cada uma
- `./scripts/reprocess-dlt.sh payment-refund-topic` devolve as pendentes de um tópico, e `--all`, as de todos

Todas as chamadas síncronas têm tempo limite e circuit breaker (Resilience4j). Quando um serviço necessário está fora do ar, a resposta é `503`.

## 📋 Requisitos

- Docker Engine 25 ou mais recente, com Docker Compose v2.20.2 ou mais recente
- Só para os scripts: `curl`, `jq` e `openssl`
- Só para os testes ou para rodar os serviços fora do Docker: Java 21

## ⚙️ Como executar com Docker

1. Clone este repositório
2. Crie o arquivo de ambiente: `cp .env.example .env`
3. Suba tudo: `docker compose up -d --build`
4. Acompanhe até todos os contêineres ficarem saudáveis: `docker compose ps`
5. A aplicação está no ar: http://localhost:8080

**Observação**: a primeira execução baixa todas as dependências e pode demorar. As imagens são sempre geradas com o código deste repositório.

Para parar os contêineres e manter os dados, execute `docker compose down`.

## 🔐 Variáveis de ambiente

Os valores do `.env.example` são só para desenvolvimento local. O arquivo `.env` é ignorado pelo Git.

| Variável | Descrição |
|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | Credenciais do PostgreSQL |
| `MONGO_USERNAME`, `MONGO_PASSWORD` | Credenciais do MongoDB |
| `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` | Conta do console do Keycloak |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Primeiro usuário com o papel ADMIN |
| `ROOM_SERVICE_CLIENT_SECRET`, `RESERVATION_SERVICE_CLIENT_SECRET`, `PAYMENT_SERVICE_CLIENT_SECRET` | Credenciais que cada serviço usa para chamar os outros |
| `RESERVATION_EXPIRATION` | Quanto tempo a reserva espera pelo pagamento antes de o quarto voltar a ficar disponível (`30m` por padrão) |
| `APP_BASE_URL` | Endereço público do gateway |
| `CORS_ALLOWED_ORIGINS` | Endereços dos frontends que podem chamar a API pelo navegador, separados por vírgula. Vazio por padrão: só as páginas do próprio gateway, como o Swagger |
| `MAIL_FROM` | Remetente dos e-mails |
| `COMPOSE_FILE` | Opcional, sobe também os contêineres da [observabilidade](#-observabilidade) |
| `GRAFANA_PASSWORD` | Senha do usuário `admin` do Grafana, necessária só para a observabilidade |

O PostgreSQL e o MongoDB só leem as credenciais quando o volume é criado. O Keycloak só importa o realm e o Grafana só define a senha na primeira vez que iniciam. Para mudar esses valores depois, recrie os volumes com `docker compose down -v`, que **apaga todos os dados**.

Todas as outras configurações ficam no **config-service**, em `services/config-service/src/main/resources/configurations`.

## 📈 Observabilidade

É opcional por causa da memória: para rodar tudo junto, dê pelo menos 6 GB ao Docker. Tire o comentário de `COMPOSE_FILE` no `.env` e execute `docker compose up -d` de novo.

- **Grafana**: http://localhost:3000, com o usuário `admin` e a senha de `GRAFANA_PASSWORD`. O painel *Hotel Reservation System* mostra reservas, pagamentos, tempos de resposta, erros, eventos pendentes e circuit breakers
- **Rastreamento**: no Grafana, abra *Explore* e escolha *Tempo*. É possível seguir um pagamento do gateway até o e-mail, passando pelos eventos do Kafka
- **Métricas**: o Prometheus encontra os serviços pelo Eureka: http://localhost:9090/targets

Os logs gravados durante uma requisição têm o id do rastreamento, mesmo sem esses contêineres: `docker compose logs | grep <id do rastreamento>`

Para desligar, comente `COMPOSE_FILE` de novo e execute `docker compose up -d --remove-orphans`.

## 🧑‍💻 Como executar um serviço fora do Docker

1. Suba só os bancos, o Keycloak, o Kafka e o MailDev: `docker compose -f docker-compose.infra.yml up -d`
2. Execute o **config-service**, depois o **discovery-service** e depois os serviços de que precisar: `./mvnw -pl services/config-service spring-boot:run`

Os serviços leem o arquivo `.env` da raiz do repositório e usam endereços `localhost` por padrão.

## 🧪 Testes

- Testes unitários: `./mvnw test`
- Testes unitários e de integração: `./mvnw verify`. Os de integração usam Testcontainers, então o Docker precisa estar no ar

### Teste de fumaça

Com todos os contêineres no ar, `./scripts/smoke-test.sh` percorre o fluxo completo: cadastro, confirmação do e-mail, login, permissões, quartos disponíveis, reserva, pagamento, cancelamento e devolução de uma mensagem com erro.

Os e-mails enviados pela aplicação aparecem no MailDev: http://localhost:1080

## 📄 Documentação da API

A documentação de todos os serviços é gerada com o Springdoc OpenAPI e fica reunida no gateway. Com a aplicação no ar, acesse http://localhost:8080/webjars/swagger-ui/index.html

Escolha o serviço no topo da página. Para chamar os endpoints, clique em **Authorize**, mantenha `hotel-reservation-swagger` como cliente e entre ou cadastre-se no Keycloak. O e-mail de confirmação chega no MailDev.

O console do Keycloak fica em http://localhost:8081 e o painel do Eureka em http://localhost:8761. Os outros serviços não são publicados fora do Docker.

## 💻 Tecnologias

- Java 21
- Spring Boot, JPA, Security e Cloud
- Spring HTTP Service Clients e Resilience4j
- Keycloak
- PostgreSQL, Flyway e MongoDB
- Apache Kafka
- OpenTelemetry, Prometheus, Tempo e Grafana
- Docker e GitHub Actions
- Testcontainers
- MailDev
