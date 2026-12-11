# Warehouse Goods Receiving Service

[![Receiving Service CI](https://github.com/kamen-kamen/Receiving-Service/actions/workflows/ci.yaml/badge.svg)](https://github.com/kamen-kamen/Receiving-Service/actions/workflows/ci.yaml)

Backend service for warehouse goods receiving.
It manages ASN processing, worker receiving sessions, barcode scanning, discrepancy detection, and asynchronous communication with downstream warehouse services.

## Workflow

<p align="center">
  <img src="docs/flowchart.png" alt="Workflow" width=1000/>
</p>

## Architecture

## Tech Stack

**Core**
- Java 25
- Spring Boot 4
- Hibernate / JPA

**Infrastructure**
- PostgreSQL
- Redis

**Security**
- Spring Security + JWT

**Testing & Quality**
- JUnit
- Mockito
- Testcontainers

**Tooling**
- Liquibase
- Docker / Docker Compose
- GitHub Actions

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
**Start Infrastructure with Docker Compose:**

   ```sh
   docker compose up -f compose-dev.yaml --build
   ```

## API Overview

Interactive API documentation and schema specifications are exposed via Swagger UI upon application launch:

**Swagger UI Endpoint**: `http://localhost:8080/swagger-ui/index.html`

## Testing

Execute unit tests:

```sh
./mvnw clean test
```

Execute the full test suite:

```sh
./mvnw clean verify
```


## Project Structure

```
```
