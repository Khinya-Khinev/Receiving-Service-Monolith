# Warehouse Goods Receiving Service

[![Receiving Service CI](https://github.com/kamen-kamen/Receiving-Service/actions/workflows/ci.yaml/badge.svg)](https://github.com/kamen-kamen/Receiving-Service/actions/workflows/ci.yaml)

Modular monolith backend service for warehouse goods receiving.
It manages Advanced Shipping Notices (ASNs), goods receipts, parallel worker receiving sessions, nested barcode scanning, discrepancy detection, asynchronous put-away handoffs, and a RAG-powered AI assistant backed by warehouse regulations.
Working in team with frontend developer [Ivan Khramoy](https://github.com/IvanKhramoy)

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
- Spring Boot `4`
- Spring Modulith `2.2.0` (JDBC event outbox + ShedLock)
- Spring AI `2.1`
- Hibernate / JPA

**Infrastructure**
- PostgreSQL + `pgvector`
- Redis (Spring Session + idempotency key store)
- Nginx

**Security**
- Spring Security + Spring Session (Redis) + CSRF (`XSRF-TOKEN`)

**Testing & Quality**
- JUnit 5, Mockito, `MockMvcTester` (`@WebMvcTest`, `@DataJpaTest`)
- Testcontainers (PostgreSQL + Redis)

**Tooling**
- Liquibase
- Docker / Docker Compose
- GitHub Actions

## Frontend [Ivan Khramoy - UI](https://github.com/IvanKhramoy/receiving-serivce-ui)

<p align="left">
  <img src="docs/frontend/frontend.png" alt="Workflow" width=300/>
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

### Running the Application

   ```sh
   docker compose up
   ```

## API Overview

Interactive API documentation and schema specifications are exposed via Swagger UI upon application launch:

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **API Versioning Guide:** [`docs/api-versioning.md`](docs/api-versioning.md)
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
│   │   │   ├── discrepanciesreport/       # Async event listener comparing expected vs. actual SKUs
│   │   │   ├── putaway/                   # Async event listener forwarding recursive HU tree for inventory service(stub)
│   │   │   ├── aichat/                    # RAG chat API, Markdown ingestion
│   │   │   ├── security/                  # Redis session auth, CSRF
│   │   │   ├── user/
│   │   │   ├── idempotency/               # Global POST X-Idempotency-Key Redis interceptor
│   │   │   ├── common/                    # Shared DTOs, errors, pagination & Markdown parser utils
│   │   │   ├── config/                    # Versioning, OpenAPI, ShedLock & Event maintenance
│   │   │   └── seed/                      # Seeders for edv env
│   │   └── resources/
│   │       ├── application*.yaml
│   │       ├── messages.properties
│   │       └── db/changelog/
├── compose-dev.yaml
├── compose.yaml
├── Dockerfile_ci
└── pom.xml
```
