# AGENTS.md

Architectural map and reference index for `receiving-service` (`com.waregang.receivingservice`). Keep this file concise and pointer-based; read referenced files directly instead of scanning the tree.

## Stack & Verification

- **Runtime**: Java 25 (virtual threads enabled), Spring Boot `4.2.0`, Spring Modulith `2.2.0` (JDBC event outbox + Jackson + ShedLock), PostgreSQL, Liquibase, Redis + Spring Session, Lombok, `com.khinya:exception-handling-spring-boot-starter` (`pom.xml`, `src/main/resources/application.yaml`).
- **Docs drift**: `README.md` and `docs/mini-docs.md` reference older JWT auth and `/api/asns`-style paths. Actual auth uses **Spring Session + Redis** (`APP_SESSION` cookie + `XSRF-TOKEN` CSRF), and domain APIs live under `/api/receiving-service/...`.
- **Commands**:
  - Unit & slice tests: `./mvnw test` (single class in PowerShell: `./mvnw test "-Dtest=ClassName"`)
  - Full suite incl. `*IT` (Docker required via Testcontainers): `./mvnw verify`
- **Repo Skills** (follow when applicable instead of duplicating here):
  - CQRS module refactoring: `.agents/skills/modulith-cqrs-refactoring/SKILL.md`
  - Unit & slice tests (`@WebMvcTest`, `@DataJpaTest`): `.agents/skills/spring-boot-testing/SKILL.md`

## Module Dependency & Event Flow

Root package: `src/main/java/com/waregang/receiving_service/` (verified by `src/test/java/com/waregang/receiving_service/modulith/ModularityTest.java`).

```text
advancedshippingnotice ──implements──▶ AsnReceivingPort (in receivingprocess)
                       ──implements──▶ AsnDiscrepancyPort (in discrepanciesreport)
receivingprocess ──calls──▶ AsnReceivingPort
                 ──uses──▶ UserPrincipal (in security)
                 ──publishes (Modulith JDBC outbox)──▶ ClosedGoodsReceiptEvent, WorkerSessionClosedEvent, OpenedGoodsReceiptEvent
discrepanciesreport ──listens──▶ ClosedGoodsReceiptEvent ──queries──▶ ReceivingQueryApi & AsnDiscrepancyPort
putaway ──listens──▶ WorkerSessionClosedEvent ──queries──▶ ReceivingQueryApi
user ──calls──▶ SecurityServiceAdapter, Authority (in security)
common (@ApplicationModule OPEN) ◀── used by all modules
```

## Module Architecture & Refs

Base Java path: `src/main/java/com/waregang/receiving_service/` (shortened below as `.../`).

### 1. `advancedshippingnotice` (CQRS, Ports & Adapters)
Manages ASNs, expected `HandlingUnitJpa`, and `ContentJpa`. Exposes no public module API of its own; implements consumer-owned ports via `AsnFacade` (Dependency Inversion).
- **Module adapter**: `.../advancedshippingnotice/internal/adapter/module/AsnFacade.java` (implements `AsnReceivingPort`, `AsnDiscrepancyPort`)
- **Web API (`/api/receiving-service/asns`, `MANAGER`)**: `.../advancedshippingnotice/internal/adapter/web/AdvancedShippingNoticeController.java`, validation in `validation/AsnRequestValidator.java`
- **Command side**: `.../advancedshippingnotice/internal/command/AsnCommandService.java`, `mapper/AsnCommandMapper.java`, `dto/*Command.java`
- **Query side (read projections, no entity hydration)**: `.../advancedshippingnotice/internal/query/AsnQueryService.java`, `projection/*Projection.java`, `serachcriteria/AsnSearchCriteria.java` *(note spelling: `serachcriteria`)*
- **Domain**: `.../advancedshippingnotice/internal/domain/AdvancedShippingNoticeJpa.java` (`AbstractAggregateRoot`), `HandlingUnitJpa.java`, `ContentJpa.java`, `ArrivalTimeline.java`
- **Infrastructure**: `.../advancedshippingnotice/internal/infrastructure/persistance/*RepositoryJpa.java` *(note spelling: `persistance`)*, `query/AsnQueryRepository.java`, `query/AsnSearchQueryRepository.java` (Criteria API projection), `specifications/AdvancedShippingNoticeSpecification.java`

### 2. `receivingprocess` (CQRS, Core Domain Engine)
Manages `GoodsReceiptJpa` lifecycle and `WorkerReceivingSessionJpa` nested LPN/SKU scanning.
- **Public boundary**:
  - `.../receivingprocess/package-info.java` (`allowedDependencies = {"advancedshippingnotice", "security", "common"}`)
  - `.../receivingprocess/AsnReceivingPort.java`, `ReceivingQueryApi.java`
  - `.../receivingprocess/dto/` (`@NamedInterface`): `AsnInfo.java`, `ReceivedUnitStructureDto.java`, `ReceivedContentStructureDto.java`
  - `.../receivingprocess/event/` (`@NamedInterface`): `OpenedGoodsReceiptEvent.java`, `ClosedGoodsReceiptEvent.java`, `WorkerSessionClosedEvent.java`
- **Web API**:
  - `/api/receiving-service/goods-receipts` (`MANAGER` writes; `MANAGER`/`WORKER` reads): `.../receivingprocess/internal/adapter/web/goodsreceipt/GoodsReceiptController.java`
  - `/api/receiving-service/receiving-sessions` (`WORKER`): `.../receivingprocess/internal/adapter/web/scanning/ReceivingProcessController.java`
- **Command side**:
  - `.../receivingprocess/internal/command/goodsreceipt/GoodsReceiptCommandService.java` (pessimistic lock on close, closes ASN via `AsnReceivingPort`, pulls & publishes aggregate events)
  - `.../receivingprocess/internal/command/scanning/ReceivingProcessCommandService.java` (joins receipt, scans nested HUs/SKUs, navigates back, completes session & publishes `WorkerSessionClosedEvent`)
- **Query side**:
  - `.../receivingprocess/internal/query/goodsreceipt/GoodsReceiptQueryService.java`
  - `.../receivingprocess/internal/query/scanning/ReceivingQueryService.java` (also implements `ReceivingQueryApi` for async listeners)
- **Domain**: `.../receivingprocess/internal/domain/GoodsReceiptJpa.java`, `WorkerReceivingSessionJpa.java` (both extend `AggregateRoot`), `ReceivedUnitJpa.java`, `ReceivedContentJpa.java`
- **Infrastructure**: `.../receivingprocess/internal/infrastructure/jpa_repositories/*RepositoryJpa.java`, `query/*QueryRepository.java`, `specifications/GoodsReceiptSpecification.java`

### 3. `discrepanciesreport` (Event-Driven Consumer)
Compares expected ASN SKU totals against actual received SKU totals after receipt closure.
- **Public port**: `.../discrepanciesreport/AsnDiscrepancyPort.java` (implemented by `AsnFacade`)
- **Listener**: `.../discrepanciesreport/internal/GoodsReceiptEventListener.java` (`@ApplicationModuleListener` on `ClosedGoodsReceiptEvent`)
- **Application & model**: `.../discrepanciesreport/internal/application/DiscrepanciesReportService.java`, `DiscrepanciesReportPort.java`, `.../model/` (`DiscrepanciesReport.java`, `DiscrepancyLine.java`, `DiscrepancyType.java`)
- **Outbound adapter**: `.../discrepanciesreport/internal/adapter/StubDiscrepanciesReportAdapter.java` (logging stub)

### 4. `putaway` (Event-Driven Consumer)
Builds nested HU put-away tree and forwards to downstream inventory on session completion.
- **Listener**: `.../putaway/internal/WorkerSessionEventListener.java` (`@ApplicationModuleListener` on `WorkerSessionClosedEvent`)
- **Application**: `.../putaway/internal/application/InventoryIntegrationService.java` (fetches unit tree via `ReceivingQueryApi`), `PutAwayMapper.java`
- **Outbound port & adapter**: `.../putaway/internal/ExternalInventoryPutAwayPort.java`, `adapter/StubExternalInventoryPutAwayAdapter.java`, `adapter/ForwardPutAwayRequest.java`
- **Module-root DTOs**: `.../putaway/ReceivedUnitDto.java`, `ReceivedContentDto.java`

### 5. `security` (Session Auth & RBAC)
Stateful HTTP Session stored in Redis (`APP_SESSION`), CSRF cookie (`XSRF-TOKEN`, ignored only for `/api/auth/login`), `@EnableMethodSecurity`.
- **Public module API**: `.../security/Authority.java` (`WORKER`, `MANAGER`, `ADMIN`), `UserPrincipal.java`, `SecurityServiceAdapter.java`
- **Config**: `.../security/configuration/SecurityConfiguration.java`, `RedisSessionConfig.java`, `CorsProperties.java`, `SessionAuthenticationLoggingFilter.java`
- **Web & app (`/api/auth/login`)**: `.../security/internal/api/AuthController.java`, `application/AuthService.java`, `CredentialsUserDetailsService.java`
- **Domain & errors**: `.../security/internal/domain/Credentials.java`, `CredentialsRepository.java`, `exception/SecurityExceptionHandler.java`

### 6. `user` (Profile & Registration, Layered)
Admin-only registration of managers/workers; creates `User` profile then delegates credential creation to `SecurityServiceAdapter`.
- **Web (`/api/users/managers`, `/api/users/workers`, `ADMIN`)**: `.../user/internal/api/UserController.java`
- **Service & domain**: `.../user/internal/application/UserService.java`, `domain/User.java`, `infrastructure/UserRepository.java`
- **Dev bootstrap**: `.../user/internal/config/DevAdminInitializer.java` (`@Profile("dev")` seeds `user@example.com` / `string`)

### 7. `common` (`@ApplicationModule(type = OPEN)`)
Cross-cutting infrastructure shared across all modules.
- **Public**: `.../common/SkuQuantityDto.java`
- **Idempotency (Redis)**: `.../common/internal/idempotency/WebMvcConfig.java`, `IdempotencyInterceptor.java`, `IdempotencyService.java`, `CachingFilter.java`
- **Outbox & locking**: `.../common/internal/events/EventPublicationMaintenance.java` (ShedLock cron/fixed-delay retry & cleanup), `ShedLockConf.java`
- **Errors**: `.../common/internal/exception_handling/JpaExceptionHandler.java`, `WebMvcExceptionHandler.java`, `error_code/*ErrorCode.java`, `infrastructure/DatabaseExceptionTranslator.java`
- **Domain helpers**: `.../common/internal/model/AggregateRoot.java`, `ReceivingMode.java`, `.../common/internal/IdGenerator.java` (UUIDv7)

### 8. `config`, Resources & Tests
- **Config & dev seeding**: `.../config/ApplicationConfiguration.java`, `OpenApiConfig.java`, `DatabaseSeeder.java` (`@Profile("dev")` high-volume COPY seeder), `DevSeedProperties.java`
- **Liquibase migrations**: `src/main/resources/db/changelog/db.changelog-master.yaml` -> `modules/{security,user,asn,receiving-process,modulith-events}/`
- **Integration & architecture tests**: `src/test/java/com/waregang/receiving_service/test_utils/BaseIT.java` (Postgres + Redis Testcontainers), `modulith/ModularityTest.java`, `modulith/ModulithEventOutboxIT.java`, `e2e/FullReceivingProcessIT.java`, shared fixtures in `test_utils/{builders,mothers}/`

## Critical Invariants & Gotchas

1. **Idempotency on every `POST`**: `IdempotencyInterceptor` intercepts **all** `POST` handlers globally and rejects requests without a non-blank `X-Idempotency-Key` header (`MissingIdempotencyHeaderException` -> `400`). Account for this in controller tests and HTTP calls.
2. **JPA & CQRS**: `spring.jpa.open-in-view=false` and `ddl-auto=validate`. Schema changes require Liquibase changelogs. Read queries must project directly (JPQL `SELECT new ...` or Criteria `cb.construct`) rather than loading JPA entities into mappers.
3. **Domain events**: `ReceivingServiceApplication` uses `spring-modulith-events-jdbc` (`republish-outstanding-events-on-restart: false`, retried by `EventPublicationMaintenance`). Aggregates in `receivingprocess` buffer events via `AggregateRoot.registerEvent(...)` and services publish via `pullDomainEvents()`.
4. **Module encapsulation**: Do not import another module's `internal.*` packages; cross-module calls must go through module-root ports/APIs/events (`ModularityTest` enforces boundaries).
