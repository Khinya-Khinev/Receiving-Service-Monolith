# Warehouse Goods Receiving Service

[![Receiving Service CI](https://github.com/Khinya-Khinev/Receiving-Service-Monolith/actions/workflows/ci.yaml/badge.svg)](https://github.com/Khinya-Khinev/Receiving-Service-Monolith/actions/workflows/ci.yaml)

Modular monolith backend service for warehouse goods receiving.
It manages Advanced Shipping Notices (ASNs), goods receipts, parallel concurrent worker receiving sessions, nested barcode scanning(simplified), discrepancy detection, asynchronous put-away handoffs, and a RAG-powered AI assistant.
Working in team with frontend developer [Ivan Khramoy](https://github.com/IvanKhramoy)

## Key Engineering Features

+ CQRS, Ports & Adapters
+ Transactional Outbox with DLQ and ShedLock
+ Idempotency guarantees built with PostgreSQL and AOP
+ Common exception handling extracted into Spring Boot starter
+ Cursor pagination & Trigram search with `pg_trgm` and GIN indexes
+ CI/CD pipeline in GitHub Actions (SonarQube static analysis, testing, uploading artifact and publishing release on creation of tag)
+ Simple AI assistant with RAG (preview)

## Modulith Architecture

<p align="center">
  <img src="docs/modules-arch.excalidraw.png" alt="Workflow" width=800/>
</p>

## Request Architecture

<p align="center">
  <img src="docs/request-flow.excalidraw.png" alt="Workflow" width=800/>
</p>

## User API Workflow

<p align="center">
  <img src="docs/user-api-workflow.excalidraw.png" alt="Workflow" width=800/>
</p>

## Tech Stack

**Core**
- Java `25` (virtual threads enabled)
- Spring Boot `4.2.0`
- AspectJ (AOP)
- Spring Modulith `2.2.0` (event outbox + ShedLock)
- Spring AI `2.1.0`
- Hibernate / JPA
- [Exceptions handling starter](https://github.com/Khinya-Khinev/Exception-Handling-Spring-Boot-Starter)

**Infrastructure**
- PostgreSQL + `pgvector`
- Liquibase
- Redis (Session storage)
- Nginx

**Security**
- Spring Security
- Spring Session
- CSRF

**Testing & Quality**
- JUnit, Mockito
- Testcontainers

**CI/CD & Deployment**

- Docker / Docker Compose
- GitHub Actions

## Frontend [Ivan Khramoy - UI](https://github.com/IvanKhramoy/receiving-serivce-ui)

<p align="left">
  <img src="docs/frontend/frontend.png" alt="Workflow" width=800/>
</p>

## Getting Started

### Prerequisites

- **JDK 25**
- **Docker**

### Configuration Setup

Clone the repository and prepare the application environment file:

```sh
cp .env.example .env
```

> **Note:** AI won't be available without api keys in .env 

### Running the Application

##### Production

```sh
docker compose up
```

##### For frontend developer 

```sh
docker compose -f compose.local.yaml up
```

##### Dev infrastructure

```sh
docker compose -f compose-dev.yaml up
```

## API Overview

Interactive API documentation and schema specifications are exposed via Swagger UI upon application launch:

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **Warehouse Regulations:** [`docs/regulation/`](docs/regulation/)


## Project Structure

```text
receiving-service-modulith/
├── src/
│   ├── main/
│   │   ├── java/com/waregang/receivingservice/
│   │   │   ├── ReceivingServiceApplication.java
│   │   │   ├── advancedshippingnotice/    # ASN CQRS module
│   │   │   ├── receivingprocess/          # Goods receipts CQRS module & worker scanning engine
│   │   │   ├── discrepanciesreport/       # Async event listener comparing expected vs. actual SKUs (stub)
│   │   │   ├── putaway/                   # Async event listener forwarding recursive HU tree for inventory service(stub)
│   │   │   ├── aichat/                    # RAG chat API, Markdown ingestion
│   │   │   ├── security/                  # Redis session auth, CSRF
│   │   │   ├── user/
│   │   │   ├── idempotency/               # Transactional @Idempotent AOP aspect & PostgreSQL keys (24h retention)
│   │   │   ├── common/                    # Shared DTOs, errors, pagination & Markdown parser utils
│   │   │   ├── config/                    # Versioning, OpenAPI, ShedLock & Event maintenance
│   │   │   └── seed/                      # Seeders for dev env
│   │   └── resources/
│   │       ├── application*.yaml
│   │       ├── messages.properties
│   │       ├── messages_ru.properties     # Russian i18n messages (Accept-Language)
│   │       └── db/changelog/
├── compose-dev.yaml
├── compose.yaml
├── Dockerfile_ci
└── pom.xml
```
