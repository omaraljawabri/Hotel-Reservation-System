# 🏨 Hotel Reservation System 

A hotel reservation system project based on  microservices architecture using Spring Cloud and Docker

## 🍃 Microservices Architecture
### This project basically consists of 8 modules:
- **Config Service**: This service basically manage the configuration of all another services, like application.yml or .properties files, etc.
- **Discovery Service**: This service is responsible for registry all another services using Eureka Service Discovery.
- **Gateway Service**: This service is responsible for handle client requests and route them to the correct service, centralizing all requests. Spring Cloud Gateway was used here.
- **Hotel Service**: This service is responsible for handling hotel data. 
- **Notification Service**: This service is basically responsible for sending emails with important informations about reservations, payments, etc.
- **Payment Service**: This service is responsible for handling payment data.
- **Reservation Service**: This service is responsible for handling reservation data. It knows which rooms are available in a period, calculates the total of the stay and doesn't allow two reservations of the same room at the same time.
- **Room Service**: This service is responsible for handling room data, like the price per night and if the room is in operation or under maintenance.

### Context
Who uses the system and what it depends on ([source](docs/diagrams/c4-context.puml)):

![C4 context diagram](docs/diagrams/c4-context.png)

### Requests
How a request goes through the services ([source](docs/diagrams/c4-containers.puml)):

![C4 container diagram of the requests](docs/diagrams/c4-containers.png)

### Events
What the services tell each other through Kafka ([source](docs/diagrams/c4-containers-events.puml)):

![C4 container diagram of the events](docs/diagrams/c4-containers-events.png)

The diagrams follow the [C4 model](https://c4model.com) and are written in PlantUML. After changing a source, render its image again:

```bash
docker run --rm -i plantuml/plantuml:1.2025.10 -tpng -pipe < docs/diagrams/c4-context.puml > docs/diagrams/c4-context.png
```

All services also use **config-service** for their settings and **discovery-service** to find each other.

## 🧭 Architecture decisions

| Decision | Reason |
|---|---|
| Keycloak instead of an own authentication service | Registration, email confirmation, login and token signing are solved problems, and the services only need the public key to validate a token |
| Services call each other directly, not through the gateway | The gateway is the entrance for clients. Internal calls don't depend on it, and Eureka already knows the addresses |
| Availability belongs to **reservation-service** | It depends on the dates of the reservations, so an exclusion constraint in a single database can refuse two reservations of the same period |
| The price is calculated on the server and stored on the reservation | The client can't choose how much to pay, and a new price doesn't change existing reservations |
| Payments confirm reservations through events | A payment doesn't fail because **reservation-service** is down. In exchange, the confirmation arrives shortly after the answer |
| Transactional outbox with polling | An event exists only if its change was saved. A few hundred milliseconds of delay are acceptable, so change data capture wasn't worth another component |
| Permissions instead of roles in the code | The code says what each endpoint does, and Keycloak says who can do it |
| One database per service | Services only depend on the API and the events of each other |

## 🔑 Authentication and authorization
Keycloak manages the users: registration, email verification, login and password recovery. The gateway and the services only validate the tokens it issues.

Each endpoint needs a permission in the format `resource:action`, like `room:create` or `reservation:cancel`. The `-all` suffix, like `reservation:read-all`, gives access to what belongs to other users. The permissions are roles of the Keycloak realm, grouped by who uses them:

- **USER**: role of everyone that registers. Can make, pay, cancel and see only their own reservations.
- **ADMIN**: has all the permissions. The first one is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
- **Services**: each one has its own credentials and only the permissions it needs to call the others. For example, only **payment-service** can read reservations.

To give someone a different access, change the roles in the Keycloak console. No service needs to be changed.

**Updating an existing installation**: Keycloak only imports the realm on the first start. If yours was created before these permissions, update it in this order. The users are kept.

1. `docker compose build`
2. `./scripts/update-keycloak-permissions.sh`, with Keycloak running. From here on, the previous version of the services doesn't accept payments
3. `docker compose up -d`

A permission given or removed later is valid when the token is renewed, within 5 minutes.

## 🛢️ Databases 
Following a microservices architecture, each service in this project has its own database. The databases used by the services are PostgreSQL as SQL database and MongoDB as NOSQL database. The services **hotel-service**, **payment-service**, **reservation-service** and **room-service** used PostgreSQL as the database and FlyWay for database migrations. While **notification-service** used MongoDB as database.

## Communication between microservices
- **Asynchronous**: events go through Apache Kafka. They are used for the emails sent by **notification-service** and for the payments:
  1. **payment-service** saves the payment and publishes the confirmation. The answer doesn't wait for the reservation.
  2. **reservation-service** confirms the reservation. If it was cancelled, expired or changed meanwhile, the payment is refused.
  3. **payment-service** refunds a refused payment.
- **Synchronous**: when an answer is needed right away, the services call each other directly over HTTP, using Spring HTTP Service Clients. The address comes from Eureka and the load is balanced by Spring Cloud LoadBalancer.

The events are saved in the database of the service, in the same transaction as the change (transactional outbox), and sent to Kafka afterwards. They aren't lost when Kafka is unavailable, and an event consumed twice has no effect the second time. A message that can't be processed goes to the `<topic>-dlt` topic.

All synchronous calls have a time limit and a circuit breaker (Resilience4j). When a required service is unavailable, the answer is `503`.

## 📋 Requirements 

- Docker Engine 25 or later with Docker Compose v2.20.2 or later
- Only for the scripts: `curl`, `jq` and `openssl`
- Only to run services outside Docker or the tests: Java 21

## ⚙️ How to start services locally with docker

1. Clone this repository
2. Create your environment file: `cp .env.example .env`
3. Start everything: `docker compose up -d --build`
4. Follow the startup until all containers are healthy: `docker compose ps`
5. The application is up! http://localhost:8080

**Note**: the first build downloads all dependencies and can take a while. The images are always built from the code in this repository.

To stop the containers and keep the data, run `docker compose down`.

## 🔐 Environment variables

The values in `.env.example` are for local development only. The `.env` file is ignored by git.

| Variable | Description |
|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL credentials |
| `MONGO_USERNAME`, `MONGO_PASSWORD` | MongoDB credentials |
| `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` | Account of the Keycloak console |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | First user with the ADMIN role |
| `ROOM_SERVICE_CLIENT_SECRET`, `RESERVATION_SERVICE_CLIENT_SECRET`, `PAYMENT_SERVICE_CLIENT_SECRET` | Credentials used by each service to call the others |
| `RESERVATION_EXPIRATION` | How long a reservation waits for the payment before the room becomes available again (`30m` by default) |
| `APP_BASE_URL` | Public address of the gateway |
| `MAIL_FROM` | Sender of the emails |
| `COMPOSE_FILE` | Optional, starts the [observability](#-observability) containers too |
| `GRAFANA_PASSWORD` | Password of the Grafana `admin` user, only needed for the observability |

PostgreSQL and MongoDB only read their credentials when the volume is created, Keycloak only imports the realm on the first start, and Grafana only sets its password on the first start. If you change them later, recreate the volumes with `docker compose down -v`, which **deletes all data**.

All the other settings are in the **config-service**, in `services/config-service/src/main/resources/configurations`.

## 📈 Observability

Optional, because of the memory: give Docker at least 6 GB to run everything together. Uncomment `COMPOSE_FILE` in your `.env` file and run `docker compose up -d` again.

- **Grafana**: http://localhost:3000, user `admin` and the password in `GRAFANA_PASSWORD`. The *Hotel Reservation System* dashboard shows reservations, payments, response times, errors, pending events and circuit breakers.
- **Traces**: in Grafana, open *Explore* and choose *Tempo*. A payment can be followed from the gateway to the email, including the events sent through Kafka.
- **Metrics**: Prometheus finds the services through Eureka: http://localhost:9090/targets

The logs written during a request have its trace id, even without these containers: `docker compose logs | grep <trace id>`

To turn it off, comment `COMPOSE_FILE` again and run `docker compose up -d --remove-orphans`.

## 🧑‍💻 How to run a service outside Docker

1. Start only the databases, Keycloak, Kafka and MailDev: `docker compose -f docker-compose.infra.yml up -d`
2. Run **config-service**, then **discovery-service**, then the services you need: `./mvnw -pl services/config-service spring-boot:run`

The services read the `.env` file from the repository root and use `localhost` addresses by default.

## 🧪 Tests

- Unit tests: `./mvnw test`
- Unit and integration tests: `./mvnw verify`. The integration tests use Testcontainers, so Docker must be running.

### Smoke test

With all the containers running, `./scripts/smoke-test.sh` goes through the complete flow: register, email confirmation, login, permissions, available rooms, reservation, payment and cancellation.

The emails sent by the application can be seen in MailDev: http://localhost:1080

##  📄  Documentation 

Springdoc-openapi was used to document all services. The documentation is centralised in the gateway: `http://localhost:8080/webjars/swagger-ui/index.html`

Choose the service at the top of the page. To call the endpoints, click on **Authorize**, keep `hotel-reservation-swagger` as the client and log in or register on Keycloak. The verification email arrives in MailDev.

The Keycloak console is at http://localhost:8081 and the Eureka dashboard at http://localhost:8761. The other services aren't published outside Docker.

**Note**: To access the documentation you need to run the application.

##  💻  Project used technologies

- Java 21 
- Spring Boot, JPA, Security and Cloud
- Docker
- PostgreSQL
- FlyWay
- MongoDB
- Apache Kafka
- Spring HTTP Service Clients
- Resilience4j
- Keycloak
- Testcontainers
- OpenTelemetry, Prometheus, Tempo and Grafana
- GitHub Actions
- MailDev
