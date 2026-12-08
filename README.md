# Fuel Service — FleetOps (G08)

![CI](https://github.com/FleetOpsProyect/grupo_08_combustible/actions/workflows/ci.yml/badge.svg?branch=develop)
![Coverage](https://img.shields.io/badge/coverage-99%25-brightgreen)
![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen?logo=springboot)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker)
![Architecture](https://img.shields.io/badge/architecture-hexagonal-informational)

Fuel microservice of **FleetOps**, the fleet management backend of FleetCorp S.A. (Desarrollo de Software III, Univalle). It handles four things:
- **Fuel records:** registers every refueling made during a route in progress.
- **Efficiency:** calculates km per gallon on every full tank.
- **Anomalous consumption:** flags a refueling when its efficiency drops more than 30 % below the vehicle average.
- **Reports:** gives Reports (G10) the cost summary.


---

## Tech stack

| Layer | Technology | Version |
|-------|-----------|---------|
| Language | Java (Temurin) | 21 LTS |
| Framework | Spring Boot (Web, Validation, Data JPA, Actuator) | 3.5.16 |
| Database | PostgreSQL (one database per service) | 16.15 |
| Migrations | Flyway | managed by Spring Boot |
| HTTP clients | Spring RestClient | managed by Spring Boot |
| Events | AWS SDK for Java v2 (SNS) | 2.59.10 |
| Resilience | Resilience4j Circuit Breaker + 2 s timeout | 2.4.0 |
| API docs | springdoc OpenAPI + Scalar | 2.8.17 |
| Metrics | Micrometer + Prometheus registry | managed by Spring Boot |
| Monitoring | Prometheus + Grafana (local, provisioned dashboards), Node Exporter + cAdvisor (EC2) | 3.13.4 / 13.0.11 / 1.9.1 / 0.49.1 |
| Tests | JUnit 5, Mockito, MockMvc, Testcontainers | managed by Spring Boot |
| Coverage | JaCoCo | 0.8.15 |
| Static analysis | Checkstyle (local) + SonarCloud (CI) | 10.26.1 / cloud |
| PR review | Qodo PR-Agent with Gemini (Google AI Studio) | 0.47.0 |
| Build | Maven Wrapper | 3.9.16 |
| Containers | Docker + Docker Compose | — |
| Image registry | Docker Hub | — |
| CI/CD | GitHub Actions | — |
| Hosting | AWS EC2 (t3.micro, free tier) | — |

---

## Architecture

The service uses a **hexagonal architecture** (ports and adapters). The core (domain and use cases) is plain Java and does not know Spring Web, JPA, HTTP or the broker. Everything outside the core goes through a port, and **dependencies always point to the center**.

```
                 ┌──────────────────── Application core ────────────────────┐
 REST request ─▶ │ Inbound   ─▶ Use cases ─▶ Domain                         │
 Scheduler    ─▶ │ ports          │                                         │
                 │                └──────▶ Outbound ports                   │
                 └──────────────────────────────┬───────────────────────────┘
                                                ▼
                     Outbound adapters: PostgreSQL · Assignments (G2) · Routes (G6) · SNS
```

| Layer | Package | Role |
|-------|---------|------|
| Domain | `.domain` | `FuelRecord`, `EfficiencyCalculator`, `AnomalyRule` (Strategy), `VehicleFuelAverage`, `FuelAnomalyDetected` |
| Inbound ports | `.application.port.in` | What the service offers: register, query, relay outbox |
| Outbound ports | `.application.port.out` | What the service needs: assignments, routes, repositories, outbox, event publisher |
| Use cases | `.application.usecase` | Orchestrate the flow; one transaction per registration |
| Inbound adapters | `.adapter.in` | `FuelRecordController` (REST) and `OutboxRelayScheduler` |
| Cross-cutting | `.crosscutting` | `CorrelationIdFilter`, `RequestValidator`, `GlobalExceptionHandler` |
| Outbound adapters | `.adapter.out` | REST clients with Circuit Breaker, JPA adapters, event publisher |
| Utilities | `.utilities` | `AppConfig`, `ClockProvider` (America/Bogota), `BeanConfiguration`, `OpenApiDocs` (Scalar) |

Key decisions, from the G08 Software Architecture Document:
- **Synchronous calls to G2 and G6:** 2 s timeout and Circuit Breaker. If either fails, the service answers 503 and stores nothing.
  They go straight to each EC2, and the `Authorization` header (Cognito JWT) of the driver's request is forwarded, because G2 and G6 validate it. G6 is asked with `GET /route?asignacion_id={id}&estado=EN_CURSO` and answers the page in `contenido`.
- **JWT check (agreed in class, 3 December):** every call to `/fuel_records` must bring a valid Cognito JWT, whether it comes through the API Gateway or straight from another service. `JwtAuthorizationFilter` checks the signature locally with the public keys of the user pool, the issuer and the expiry, then the role in `cognito:groups`: `POST` driver, `GET /fuel_records` fleet admin, `GET /fuel_records/{id}` both. No token or an invalid one gives 401 `UNAUTHENTICATED`; a role that cannot use the operation gives 403 `FORBIDDEN`. It is on only when `COGNITO_ISSUER` has a value, so local runs and CI work without it.
- **Transactional Outbox:** the events are saved in the same transaction as the fuel record and published to SNS right after the commit. A periodic run (`OUTBOX_RELAY_INTERVAL_MS`) retries the ones SNS did not receive.
- **Anomaly rule:** an anomaly is a drop of more than 30 % against the vehicle average. It needs at least 2 previous efficiencies, and anomalous values never enter the average. Both values are configurable.
- **Contract:** English and snake_case, dates in GMT-5, and a common error body (`code`, `message`, `timestamp`, `path`, `errors`).

---

## Environments

| Environment | URL | Trigger |
|-------------|-----|---------|
| Local | `http://localhost:8088` | `docker compose up` |
| AWS EC2 | `http://<EC2_IP>:<APP_PORT>` | Continuous deployment on every push to `main` |
| Prometheus (local service) | `http://localhost:9090` | Started with the service |
| Grafana (local service) | `http://localhost:3000` | Dashboard *Fuel Service (G08)*, user from `.env` |
| Prometheus (EC2 monitoring) | `http://localhost:19090` | `docker compose -f monitoring/ec2/docker-compose.yml up -d` (see [Monitoring of EC2](#monitoring-of-ec2)) |
| Grafana (EC2 monitoring) | `http://localhost:13000` | Same command, user from `monitoring/ec2/.env` |

---

## Quick start

### Local (Docker)

```bash
git clone https://github.com/FleetOpsProyect/grupo_08_combustible.git && cd grupo_08_combustible

cp .env.example .env
# Every variable is documented inside .env.example

docker compose up --build
```

| Service | URL |
|---------|-----|
| API | http://localhost:8088/fuel_records |
| API reference (Scalar) | http://localhost:8088/scalar |
| OpenAPI JSON | http://localhost:8088/v3/api-docs |
| Health | http://localhost:8088/health |
| Prometheus metrics (management port) | http://localhost:18001/prometheus |
| Prometheus | http://localhost:9090 |
| Grafana (dashboard *Fuel Service (G08)*) | http://localhost:3000 |

> **Note:** `POST /fuel_records` calls the real Assignments (G2, `GET /assignment/{assignment_id}`) and Telemetry and Routes (G6) services, by IP (`ASSIGNMENTS_BASE_URL`, `ROUTES_BASE_URL`). Their security groups let in the EC2 of this service, so from a developer machine that call may answer 503 `DEPENDENCY_UNAVAILABLE`; the queries (`GET /fuel_records`) always work. `vehicle_id` is free text, as G2 and G6 send it (for example `veh-1`). Locally and in CI `FUEL_EVENTS_TOPIC_ARN` is empty, so the events are written to the log instead of SNS.

To start again with an empty database: `docker compose down -v`.

### From IntelliJ IDEA (service running natively)

The service reads the `.env` file of the project root by itself, so the IDE needs no extra configuration. The default values of `.env.example` point to `localhost`.

1. Open the project folder in IntelliJ. It is detected as a Maven project; set the **Project SDK to Java 21**.
2. Copy the configuration: `cp .env.example .env`.
3. Start the database. Choose one option:
   - **With Docker (only the database):**
     ```bash
     docker compose up -d fuel-db
     ```
     PostgreSQL is published on port **5433** (so it does not clash with a native PostgreSQL on 5432).
   - **Without Docker:**
     - Use a native PostgreSQL 16 and create the database:
       ```sql
       CREATE USER fuel_user WITH PASSWORD 'change_me_local_password';
       CREATE DATABASE fleetops_fuel OWNER fuel_user;
       ```
       Then set `DB_URL=jdbc:postgresql://localhost:5432/fleetops_fuel` in `.env`.
4. Run `FuelApplication` (green arrow next to `main`). Flyway creates the tables on startup.

| Service | URL |
|---------|-----|
| API | http://localhost:8080/fuel_records |
| API reference (Scalar) | http://localhost:8080/scalar |
| Health | http://localhost:8080/health |

> Unit tests run from IntelliJ without Docker. The persistence integration test (Testcontainers) is skipped automatically when Docker is not running.

### Tests and coverage

```bash
./mvnw test -Dcheckstyle.skip   # Unit tests (domain and use cases use mocks, no DB)
./mvnw verify                   # Unit + integration tests, Checkstyle and JaCoCo gates
```

On Windows PowerShell use `.\mvnw.cmd` instead of `./mvnw`.

- **Coverage gates:** the build fails if `domain` or `application` drop below **100 %** of lines and branches, or if the whole service drops below **80 %**.
- **Coverage report:** `target/site/jacoco/index.html`.
- **Docker requirement:** the persistence adapters are tested against a real PostgreSQL 16 with Testcontainers, so Docker must be running.

---

## API endpoints

| Method | Path | Role | Responses |
|--------|------|------|-----------|
| POST | `/fuel_records` | `DRIVER` | 201, 400, 404, 409, 422, 503 |
| GET | `/fuel_records/{id}` | `FLEET_ADMIN`, `DRIVER`, internal services | 200, 400, 404 |
| GET | `/fuel_records` | `FLEET_ADMIN`, Reports (G10) | 200 with `summary`, 400 |
| GET | `/health` | Internal (no authentication) | 200, 503 |
| GET | `/prometheus` | Prometheus, only on `MANAGEMENT_PORT` (18001) | 200 |

Actuator (`/health`, `/prometheus`) listens on its own port, `MANAGEMENT_PORT`, so API clients never reach the metrics. `GET /health` is also answered on the API port by `HealthController`, because the API Gateway and the Docker healthcheck call it there.

`GET /fuel_records` filters: `vehicle_id`, `assignment_id`, `route_id`, `anomalous_consumption`, `date_from`, `date_to`, `page` (from 0) and `size` (1 to 100).

Request body of `POST /fuel_records`:

```json
{
  "assignment_id": "41c5460e-add4-4984-8f8a-c097948b0d1b",
  "gallons_purchased": 10.5,
  "total_cost": 157500.00,
  "odometer_km": 45210.0,
  "full_tank": true
}
```

**Published events**, both in the SNS topic `fleetops_fuel_events` (standard, `us-east-2`):

| Event (`event_type` attribute) | When | Consumer |
|--------------------------------|------|----------|
| `fuel_record_registered_event` | Every fuel record stored (201) | Reports (G10), for its fuel projection |
| `fuel_anomaly_detected_event`  | The fuel record is anomalous consumption | Notifications (G4) |

- Anomaly events include `data.vehicle_plate` (G7 `GET /vehicles/{id}`, field `plate`) and
  `data.driver_name` (G9 `GET /drivers/{id}`, field `full_name`). Configure trusted internal
  `VEHICLES_BASE_URL` and `DRIVERS_BASE_URL` in the service environment. No caller JWT is forwarded to these
  services. An unavailable lookup produces `null` for that field without blocking the alert; existing IDs
  remain available for the notification fallback. Normal refuelings do not call G7 or G9.
- Both use the shared envelope: `event_id`, `event_type`, `occurred_at`, `source`, `correlation_id`, `data`.
- The message is the raw JSON and the event name also goes in the `event_type` message attribute. Each consumer subscribes its standard SQS queue with a filter policy on it and raw message delivery.
- Delivery is at least once: consumers deduplicate by `event_id`.

> **Note:** authentication and roles are handled by the AWS API Gateway (`fleetops-authorizer`, see below), before the request reaches the service. Checking that a driver only registers fuel on their own assignment (403) belongs to phase 2 of the shared conventions.

---

## API Gateway

Users reach the service through the shared HTTP API `fleetops-api` (AWS API Gateway, `us-east-1`). Calls between services stay direct.

| Route in the Gateway | Integration (HTTP URI, method `ANY`) | Allowed roles |
|----------------------|--------------------------------------|---------------|
| `POST /fuel_records` | `http://<ELASTIC_IP>:<APP_PORT>/fuel_records` | `DRIVER` |
| `GET /fuel_records` | same as above | `FLEET_ADMIN` |
| `GET /fuel_records/{id}` | `http://<ELASTIC_IP>:<APP_PORT>/fuel_records/{id}` | `FLEET_ADMIN`, `DRIVER` |

- **Integrations:** one per route shape, not per method; query filters pass through by themselves.
- **Authorizer:** every route has the Lambda authorizer `fleetops-authorizer`, whose `CATALOG` maps each route to its roles.
- **Requirements on the instance:** Elastic IP, `APP_PORT` open in the security group, plain HTTP, `/health` answering 200, and `restart: unless-stopped` in `docker-compose.prod.yml`.
- **If the Elastic IP changes,** the integration URIs must be updated in the Gateway.
- **If a route changes,** the `CATALOG` of the authorizer must be updated by its owner.

---

## Monitoring of EC2

Following the course dojo *Monitoreo de EC2 con Prometheus y Grafana*, production only runs the **exporters**. Prometheus and Grafana run on each developer's machine and pull the metrics from the instance every 15 s (pull model), so nothing extra is installed in production.

| Component | Where | Port | Exposes |
|-----------|-------|------|---------|
| Node Exporter | EC2 | 19100 | OS metrics: CPU, memory, disk, network |
| cAdvisor | EC2 | 18080 | Metrics of each Docker container |
| Fuel service (Actuator) | EC2 | 18001 (`MANAGEMENT_PORT`) | `/prometheus`, apart from the API port |
| Prometheus | Developer machine | 19090 | Scrapes the three targets above |
| Grafana | Developer machine | 13000 | Dashboards *Fuel Service (G08)* (provisioned) and *Node Exporter Full* (ID 1860) |

Every port is non-standard, and the local ones are bound to `127.0.0.1` only.

**Security group of the instance:** inbound rules for **19100**, **18080** and **18001** with the IP of each team member as source (`/32`, "My IP"). Never `0.0.0.0/0`. Ports 9090 and 3000 are no longer needed.

**Run it:**

```bash
cp monitoring/ec2/.env.example monitoring/ec2/.env   # set EC2_HOST to the public IP of the instance
docker compose -f monitoring/ec2/docker-compose.yml up -d
```

**Check it:**
1. `http://localhost:19090/targets`: `ec2-node`, `ec2-docker` and `fuel-service` are **UP**; the query `up` returns 1 for the three jobs.
2. `http://localhost:13000` → *Connections → Data sources → Prometheus → Save & test*.
3. *Dashboards → New → Import* → `1860` → datasource **Prometheus** → *Import* (Node Exporter Full, job `ec2-node`).

**Variables on the instance** (in `~/fleetops-fuel-service/.env`, besides the ones of `.env.example`): `MANAGEMENT_PORT=18001`, `NODE_EXPORTER_PORT=19100`, `CADVISOR_PORT=18080`.

---

## CI pipeline

`.github/workflows/ci.yml` runs on every pull request and push to `develop`:

1. Unit and integration tests
2. Coverage gate (JaCoCo)
3. Static analysis (Checkstyle)
4. Build of the deployable jar
5. Build of the Docker image
6. **SonarCloud** analysis, waiting for the Quality Gate
7. **Qodo** review, only on pull requests to `develop`

SonarCloud and Qodo run only on `develop`, as asked in class, so the monthly Qodo reviews are not spent on every developer push. SonarCloud uses **CI-based analysis**: the `sonarcloud` job analyzes every pull request and push to `develop` and fails if the Quality Gate does not pass. Automatic analysis must stay off (*Administration → Analysis method*), because SonarCloud rejects a CI analysis while the automatic one is on.

## CD pipeline

`.github/workflows/cd.yml` runs on every push to `main` (a release merged from `develop`):

1. Builds the image and pushes it to Docker Hub as `latest` and with the commit hash
2. Copies `docker-compose.prod.yml` to the EC2 instance
3. Runs `docker compose pull` and `docker compose up -d` on the instance

**One-time setup of the EC2 instance** (Amazon Linux 2023, t3.micro, `APP_PORT` open in the security group and the monitoring ports open to the team IPs, see [Monitoring of EC2](#monitoring-of-ec2)):

```bash
sudo dnf install -y docker && sudo systemctl enable --now docker && sudo usermod -aG docker ec2-user
sudo mkdir -p /usr/libexec/docker/cli-plugins
sudo curl -SL https://github.com/docker/compose/releases/download/v2.39.4/docker-compose-linux-x86_64 -o /usr/libexec/docker/cli-plugins/docker-compose
sudo chmod +x /usr/libexec/docker/cli-plugins/docker-compose
# 2 GB of swap: the t3.micro has 1 GB of RAM for the service and the exporters (the database is on Neon)
sudo dd if=/dev/zero of=/swapfile bs=1M count=2048 && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
mkdir -p ~/fleetops-fuel-service   # then create ~/fleetops-fuel-service/.env from .env.example
```

The instance must be running for the deployment to work.

**SNS topic of the events** (one time, in the AWS account of the instance):

1. Create the standard topic `fleetops_fuel_events` in `us-east-2` and put its ARN in `FUEL_EVENTS_TOPIC_ARN` of the instance `.env`.
2. Give the instance an IAM role whose only permission is `sns:Publish` on that topic. The SDK takes the credentials from the role, so no AWS key goes in `.env`.
3. Set the instance metadata hop limit to 2, so the container can read the role credentials (IMDSv2).
4. Add each consumer account to the topic access policy with `sns:Subscribe`; the consumer subscribes its own SQS queue.

## Secrets and variables

Configure in *Settings → Secrets and variables → Actions*:

| Type | Name | Purpose |
|------|------|---------|
| Secret | `SONAR_TOKEN` | SonarCloud token |
| Variable | `SONAR_PROJECT_KEY` | `FleetOpsProyect_grupo_08_combustible` |
| Variable | `SONAR_ORGANIZATION` | `fleetopsproyect-1` |
| Secret | `GEMINI_API_KEY` | Google AI Studio key used by Qodo PR-Agent |
| Variable | `QODO_ENABLED` | `true` to run the Qodo review |
| Secret | `DOCKERHUB_USERNAME` | Docker Hub user that owns the image |
| Secret | `DOCKERHUB_TOKEN` | Docker Hub access token (read and write) |
| Secret | `EC2_HOST` | Public IP or DNS of the EC2 instance |
| Secret | `EC2_USER` | SSH user of the instance (`ec2-user`) |
| Secret | `EC2_SSH_KEY` | Private key (`.pem`) of the instance |
| Variable | `CD_ENABLED` | `true` to run the deployment |

**Branching:**
- `main` holds the released version and `develop` integrates the team; both are protected.
- Each developer works on their own branch and merges into `develop` through a pull request with one approval and a green pipeline.

> On Windows, mark the wrapper as executable before the first commit: `git update-index --chmod=+x mvnw`.

---

## Project structure

```
fleetops-fuel-service/
├── .env.example                ← Every environment variable, documented
├── docker-compose.yml          ← PostgreSQL 16 + the service + Prometheus and Grafana
├── docker-compose.prod.yml     ← Service + exporters on EC2, using the image from Docker Hub
├── Dockerfile                  ← Multi-stage build, non-root runtime user
├── checkstyle.xml              ← Local static analysis rules
├── pom.xml
├── .github/workflows/ci.yml    ← CI: tests, coverage, Checkstyle, build, SonarCloud, Qodo
├── .github/workflows/cd.yml    ← CD: Docker Hub + deployment to AWS EC2
├── monitoring/                 ← Prometheus scrape config, Grafana datasource and dashboard
│   └── ec2/                    ← Local Prometheus + Grafana that monitor the EC2 instance (dojo)
└── src/
    ├── main/java/co/edu/univalle/fleetops/fuel/
    │   ├── domain/             ← Business rules, plain Java
    │   ├── application/
    │   │   ├── port/in/        ← Inbound ports (use case interfaces)
    │   │   ├── port/out/       ← Outbound ports
    │   │   ├── usecase/        ← Use case implementations
    │   │   ├── query/          ← Filters, page and summary
    │   │   └── exception/
    │   ├── adapter/
    │   │   ├── in/rest/        ← FuelRecordController + DTOs
    │   │   ├── in/scheduler/   ← OutboxRelayScheduler
    │   │   ├── out/rest/       ← Assignments and Routes clients + Resilience4j
    │   │   ├── out/persistence/← JPA entities, repositories and adapters
    │   │   └── out/event/      ← Event publisher: SNS, or the log when there is no topic
    │   ├── crosscutting/       ← Correlation id, validation, error handling
    │   └── utilities/          ← Configuration, clock, wiring, API docs
    ├── main/resources/
    │   ├── application.yml
    │   └── db/migration/       ← Flyway: fuel_records, vehicle_fuel_averages, outbox_events
    └── test/                   ← Unit tests (Mockito), MockMvc, Testcontainers
```
