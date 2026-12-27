# Etapa 1 (Ambiente): plano de implementação

> **Para agentes:** use `superpowers:executing-plans` para executar tarefa a tarefa. Os passos usam checkbox (`- [ ]`).

**Objetivo:** subir o sistema com um comando a partir de um clone novo, sem segredos no código e com um teste de ponta a ponta.

**Arquitetura:** o Config Server é a única fonte de configuração e repassa placeholders; cada serviço os resolve com o próprio ambiente. Um `Dockerfile` único gera a imagem de cada serviço. A infra fica em um compose próprio, incluído pelo principal.

**Tecnologias:** Java 21, Spring Boot 3.4.1, Spring Cloud 2024.0.0, Docker Compose, Bash, `curl`, `jq`.

**Design:** [2026-12-27-etapa-1-ambiente-design.md](../specs/2026-12-27-etapa-1-ambiente-design.md)

## Restrições globais

- Não mudar comportamento em Java, só extrair valores fixos.
- Não atualizar Spring, criar POM pai, CI ou Actuator (etapa 2).
- Imagens: `postgres:17.12-alpine`, `apache/kafka:4.3.2`, `mongo:8.0.40`, `maildev/maildev:2.2.1`.
- Portas publicadas só em `127.0.0.1`.
- Segredos sem valor padrão; no compose, `${X:?defina X no arquivo .env}`.
- Propriedades próprias com prefixo `hotel-reservation`, lidas com `@Value`.
- Commits convencionais em português, minúsculos, no infinitivo.

## Foco da revisão

1. Segredo ausente no `.env`: a subida para e informa o nome da variável (tarefa 3).
2. Config Server fora do ar: o serviço falha em vez de subir sem configuração (tarefa 3).
3. Teste de fumaça repetido no mesmo banco: passa de novo (tarefa 4).
4. `docker compose down` e `up`: dados do Postgres e do MongoDB continuam (tarefa 4).
5. Serviço rodando fora do Docker: lê o `.env` e conecta em `localhost`, inclusive no Kafka (tarefa 4).

---

### Tarefa 1: Configuração externalizada

**Arquivos**
- Criar: `.env.example`
- Modificar: `.gitignore`, `config-service/src/main/resources/configurations/*.yml`, `*/src/main/resources/application.yml` (menos o do `config-service`)

**Produz**
- Segredos: `DB_USERNAME`, `DB_PASSWORD`, `MONGO_USERNAME`, `MONGO_PASSWORD`, `AUTH_TOKEN_SECRET`, `SYSTEM_TOKEN_EMAIL`, `SYSTEM_TOKEN_PASSWORD`
- Com padrão: `APP_BASE_URL`, `GATEWAY_URL` (`http://localhost:8080`), `MAIL_FROM`, `CONFIG_SERVER_URL`, `EUREKA_URL`, `KAFKA_BOOTSTRAP_SERVERS` (`localhost:9092`), `DB_HOST`, `DB_PORT` (portas atuais por serviço), `MONGO_HOST`, `MONGO_PORT`, `MAIL_HOST`, `MAIL_PORT`
- Propriedades: `hotel-reservation.base-url`, `hotel-reservation.gateway.url`, `hotel-reservation.mail.from`

- [x] Trocar os valores fixos por placeholders e remover `name.value` e o usuário e a senha do SMTP.
- [x] Importar nos `application.yml`: `.env` da pasta atual, `.env` da pasta acima e Config Server em `${CONFIG_SERVER_URL:http://localhost:9999}`.
- [x] Verificar: `git grep c1c1054f -- ':!docs'` não encontra nada.
- [x] Commit: `feat(config): externalizar segredos e endereços em variáveis de ambiente`

### Tarefa 2: Valores fixos no código Java

**Arquivos**
- Modificar: `clients/*.java` em `room-service`, `reservation-service` e `payment-service` (12 URLs); `UserService.java`, `ChangePasswordService.java`, `EmailService.java`

**Consome:** propriedades da tarefa 1.

- [x] Feign: `url = "${hotel-reservation.gateway.url}/api/v1/<recurso>"`.
- [x] Links: `@Value("${hotel-reservation.base-url}") private String baseUrl`.
- [x] Remetente: `@Value("${hotel-reservation.mail.from}") private String mailFrom`, no lugar de `MAIL_SENDER`.
- [x] Verificar: `git grep -E 'localhost|gateway-service:8080|omartest' -- '*.java'` não encontra nada e os 5 serviços compilam.
- [x] Commit: `refactor: substituir urls e remetente fixos por propriedades`

### Tarefa 3: Containers

**Arquivos**
- Criar: `Dockerfile`, `.dockerignore`, `docker-compose.infra.yml`, `docker-compose.yml`
- Remover: `docker-compose-db.yml`, `docker-compose-services.yml`

**Produz:** serviços do compose com os nomes atuais (`postgres-auth`, `mongodb`, `mail-dev`, `config-service`...), Kafka em `kafka:29092` (containers) e `localhost:9092` (máquina).

- [x] `Dockerfile` com `ARG SERVICE`, cache do Maven por serviço, usuário sem privilégios e `MaxRAMPercentage=75`.
- [x] Infra com healthchecks, volume do MongoDB em `/data/db` e Kafka em KRaft.
- [x] Serviços com memória de 512 MB, `SPRING_CLOUD_CONFIG_FAIL_FAST=true` e só os segredos que cada um usa.
- [x] Verificar: `docker compose config -q` passa; sem `AUTH_TOKEN_SECRET`, falha citando a variável.
- [x] Verificar: `docker compose up -d --build --wait` termina com todos saudáveis.
- [x] Verificar: um serviço com Config Server inacessível encerra com erro.
- [x] Commit: `build: unificar o docker compose e gerar as imagens a partir do código`

### Tarefa 4: Teste de fumaça

**Arquivos**
- Criar: `scripts/smoke-test.sh`

**Consome:** ambiente da tarefa 3 e `.env`.

- [x] Escrever o fluxo do design: cadastro, e-mail, login, hotel e quartos, reserva, pagamento, cancelamento e e-mails.
- [x] Verificar: passa duas vezes seguidas.
- [x] Verificar: falha com código diferente de zero quando um serviço está parado.
- [x] Verificar: os dados continuam após `down` e `up`.
- [x] Verificar: `notification-service` roda fora do Docker, só com o `.env`.
- [x] Commit: `test: adicionar teste de fumaça do fluxo de reserva`

### Tarefa 5: Documentação

**Arquivos**
- Modificar: `README.md`

- [x] Atualizar como subir, variáveis, uso pela IDE, teste de fumaça e tecnologias.
- [x] Repetir os comandos do README em um clone novo.
- [x] Commit: `docs: atualizar o readme com o novo ambiente`
