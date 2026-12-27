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
- **Reservation Service**: This service is responsible for handling reservation data.
- **Room Service**: This service is responsible for handling room data.

## 🔑 Authentication and authorization
Keycloak manages the users: registration, email verification, login and password recovery. The gateway and the services only validate the tokens it issues.

- **USER**: role of everyone that registers. Can make, pay, cancel and see only their own reservations.
- **ADMIN**: manages hotels, rooms and all reservations. The first one is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
- **SERVICE**: used by the services to call each other. Each one has its own credentials.

## 🛢️ Databases 
Following a microservices architecture, each service in this project has its own database. The databases used by the services are PostgreSQL as SQL database and MongoDB as NOSQL database. The services **hotel-service**, **payment-service**, **reservation-service** and **room-service** used PostgreSQL as the database and FlyWay for database migrations. While **notification-service** used MongoDB as database.

## Communication between microservices
Two types of communication were used to communicate between micro services: synchronous and asynchronous. OpenFeign was used for synchronous communication, while Apache Kafka was used for asynchronous communication. **The communication scheme is:**

- Communication between any service and notification-service: Apache Kafka.
- Communication between two services that there are not notification-service: OpenFeign

## 📋 Requirements 

- Docker Engine 25 or later with Docker Compose v2.20.2 or later
- Only for the smoke test: `curl`, `jq` and `openssl`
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
| `APP_BASE_URL` | Public address of the gateway |
| `MAIL_FROM` | Sender of the emails |

PostgreSQL and MongoDB only read their credentials when the volume is created, and Keycloak only imports the realm on the first start. If you change them later, recreate the volumes with `docker compose down -v`, which **deletes all data**.

All the other settings are in the **config-service**, in `src/main/resources/configurations`.

## 🧑‍💻 How to run a service outside Docker

1. Start only the databases, Keycloak, Kafka and MailDev: `docker compose -f docker-compose.infra.yml up -d`
2. Run **config-service**, then **discovery-service**, then the services you need: `./mvnw -pl config-service spring-boot:run`

The services read the `.env` file from the repository root and use `localhost` addresses by default.

## 🧪 Tests

- Unit tests: `./mvnw test`
- Unit and integration tests: `./mvnw verify`. The integration tests use Testcontainers, so Docker must be running.

### Smoke test

With all the containers running, `./scripts/smoke-test.sh` goes through the complete flow: register, email confirmation, login, permissions, reservation, payment and cancellation.

The emails sent by the application can be seen in MailDev: http://localhost:1080

##  📄  Documentation 

Springdoc-openapi was used to document all services. You can access the individual documentation for each service by following the links below or the centralised documentation on the gateway-service at the following link: `http://localhost:8080/webjars/swagger-ui/index.html`

### 📄 Links to each service documentation: 

- `http://localhost:8010/swagger-ui/index.html` - **Hotel Service**
- `http://localhost:8020/swagger-ui/index.html` -  **Room Service**
- `http://localhost:8030/swagger-ui/index.html` -   **Reservation Service**
- `http://localhost:8040/swagger-ui/index.html` -    **Payment Service**

To call the endpoints, use the centralised documentation: click on **Authorize**, keep `hotel-reservation-swagger` as the client and log in or register on Keycloak. The verification email arrives in MailDev.

The Keycloak console is at http://localhost:8081.

**Note**: To access the documentation you need to run the application.

##  💻  Project used technologies

- Java 21 
- Spring Boot, JPA, Security and Cloud
- Docker
- PostgreSQL
- FlyWay
- MongoDB
- Apache Kafka
- OpenFeign
- Keycloak
- Testcontainers
- GitHub Actions
- MailDev
