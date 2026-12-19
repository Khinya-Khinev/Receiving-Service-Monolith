# AGENTS.md

Architectural map and reference index for `receiving-service` (`com.waregang.receivingservice`). Keep this file concise and pointer-based; read referenced files directly instead of scanning the tree.

## Stack & Verification

- **Runtime**: Java 25 (virtual threads enabled), Spring Boot `4.2.0`, Spring Modulith `2.2.0` (JDBC event outbox + Jackson + ShedLock `7.12.0`), Spring AI `2.1.0` (`spring-ai-starter-model-openai` + `pgvector` + `spring-ai-rag`), PostgreSQL, Liquibase, Redis + Spring Session, Lombok, `com.khinya:exception-handling-spring-boot-starter` `0.0.1` (`pom.xml`, `src/main/resources/application.yaml`).
- **API versioning & docs drift**: `README.md` and `docs/mini-docs.md` reference older JWT auth and unversioned `/api/asns`-style paths. Actual auth uses **Spring Session + Redis** (`APP_SESSION` cookie + `XSRF-TOKEN` CSRF), and domain APIs use Spring MVC API versioning (`spring.mvc.apiversion.default: "2"`) under `/api/receiving-service/.../{version}/...` (`v2` and `v3`).
- **Commands**:
  - Unit & slice tests: `./mvnw test` (single class in PowerShell: `./mvnw test "-Dtest=ClassName"`)
  - Full suite incl. `*IT` (Docker required via Testcontainers): `./mvnw verify`
- **Repo Skills** (follow when applicable instead of duplicating here):
  - CQRS module refactoring: `.agents/skills/modulith-cqrs-refactoring/SKILL.md`
  - Unit & slice tests (`@WebMvcTest`, `@DataJpaTest`): `.agents/skills/spring-boot-testing/SKILL.md`

## Module Dependency & Event Flow

Root package: `src/main/java/com/waregang/receivingservice/` (verified by `src/test/java/com/waregang/receivingservice/modulith/ModularityTest.java`, currently passing).

```text
advancedshippingnotice ──implements──▶ AsnReceivingPort (in receivingprocess)
                       ──implements──▶ AsnDiscrepancyPort (in discrepanciesreport)
                       ──calls──────▶ ReceivingTotalsApi (in receivingprocess)
                       ──uses───────▶ UserPrincipal (in security), common
receivingprocess ──calls──▶ AsnReceivingPort (outbound port, DIP)
                 ──uses───▶ UserPrincipal (in security), common
                 ──publishes (Modulith JDBC outbox)──▶ ClosedGoodsReceiptEvent, WorkerSessionClosedEvent, OpenedGoodsReceiptEvent*
discrepanciesreport ──listens──▶ ClosedGoodsReceiptEvent ──queries──▶ ReceivingQueryApi & AsnDiscrepancyPort
putaway ──listens──▶ WorkerSessionClosedEvent ──queries──▶ ReceivingQueryApi
aichat ──uses──▶ UserPrincipal (in security), common (fileutils, IdGenerator), pgvector & external OpenAI-compatible API
user ──calls──▶ SecurityServiceAdapter, Authority (in security), common
common ──catches──▶ idempotency exceptions (WebMvcExceptionHandler)
idempotency ──registers──▶ RequestLoggingInterceptor (in config)
```
`*` `OpenedGoodsReceiptEvent` is published to the outbox on receipt open, but currently has no `@ApplicationModuleListener` in this repo.

## Module Architecture & Refs

Base Java path: `src/main/java/com/waregang/receivingservice/` (shortened below as `.../`).

### 1. `advancedshippingnotice` (CQRS, Ports & Adapters)
Manages ASNs, expected `HandlingUnitJpa`, and `ContentJpa`. Exposes no public module API of its own; implements consumer-owned ports via `AsnFacade` (Dependency Inversion) and queries `ReceivingTotalsApi` for ASN summary totals.
- **Module adapter**: `.../advancedshippingnotice/internal/adapter/module/AsnFacade.java` (implements `AsnReceivingPort`, `AsnDiscrepancyPort`)
- **Web API (`/api/receiving-service/asns/{version}`, `MANAGER`)**: `.../advancedshippingnotice/internal/adapter/web/AdvancedShippingNoticeController.java`, validation in `validation/AsnRequestValidator.java`
- **Command side**: `.../advancedshippingnotice/internal/command/AsnCommandService.java`, `mapper/AsnCommandMapper.java`, `dto/*Command.java`
- **Query side (read projections, no entity hydration)**: `.../advancedshippingnotice/internal/query/AsnQueryService.java` (injects `ReceivingTotalsApi` for `getSummaryById`), `projection/*Projection.java`, `serachcriteria/*SearchCriteria.java` *(note spelling: `serachcriteria`)*
- **Domain**: `.../advancedshippingnotice/internal/domain/AdvancedShippingNoticeJpa.java`, `HandlingUnitJpa.java`, `ContentJpa.java`, `ArrivalTimeline.java`
- **Infrastructure**: `.../advancedshippingnotice/internal/infrastructure/persistance/*RepositoryJpa.java` *(note spelling: `persistance`)*, `query/*QueryRepository.java`, `specifications/*Specification.java`, `AsnConstraintErrorMapping.java`

### 2. `receivingprocess` (CQRS, Core Domain Engine)
Manages `GoodsReceiptJpa` lifecycle and `WorkerReceivingSessionJpa` nested LPN/SKU scanning. Zero compile-time imports of `advancedshippingnotice` (depends only on `security` and `common`).
- **Public boundary**:
  - `.../receivingprocess/package-info.java` (`@ApplicationModule`, default encapsulation)
  - Outbound port (required): `.../receivingprocess/AsnReceivingPort.java`
  - Inbound APIs (provided): `.../receivingprocess/ReceivingQueryApi.java` (event-consumer callbacks), `.../receivingprocess/ReceivingTotalsApi.java` (ASN summary totals)
  - `.../receivingprocess/dto/` (`@NamedInterface`): `AsnInfo.java`, `ReceivedTotalsDto.java`, `ReceivedUnitStructureDto.java`, `ReceivedContentStructureDto.java`
  - `.../receivingprocess/event/` (`@NamedInterface`): `OpenedGoodsReceiptEvent.java`, `ClosedGoodsReceiptEvent.java`, `WorkerSessionClosedEvent.java`
- **Web API**:
  - `/api/receiving-service/goods-receipts/{version}` (`MANAGER` writes; `MANAGER`/`WORKER` reads, `v2` & `v3` cursor): `.../receivingprocess/internal/adapter/web/goodsreceipt/GoodsReceiptController.java`
  - `/api/receiving-service/receiving-sessions/{version}` (`WORKER`, `v2` & `v3` validate-on-scan): `.../receivingprocess/internal/adapter/web/scanning/ReceivingProcessController.java`
- **Command side**:
  - `.../receivingprocess/internal/command/goodsreceipt/GoodsReceiptCommandService.java` (pessimistic lock on close, closes ASN synchronously via `AsnReceivingPort`, pulls & publishes aggregate events)
  - `.../receivingprocess/internal/command/scanning/ReceivingProcessCommandService.java` (joins receipt with lock, scans nested HUs/SKUs, navigates back, completes session & publishes `WorkerSessionClosedEvent`)
- **Query side**:
  - `.../receivingprocess/internal/query/goodsreceipt/GoodsReceiptQueryService.java` (implements `ReceivingTotalsApi`)
  - `.../receivingprocess/internal/query/scanning/ReceivingQueryService.java` (implements `ReceivingQueryApi`)
- **Domain**: `.../receivingprocess/internal/domain/GoodsReceiptJpa.java`, `WorkerReceivingSessionJpa.java` (both extend `common.model.AggregateRoot`), `ReceivedUnitJpa.java`, `ReceivedContentJpa.java`
- **Infrastructure**: `.../receivingprocess/internal/infrastructure/jpa_repositories/*RepositoryJpa.java`, `query/*QueryRepository.java`, `specifications/GoodsReceiptSpecification.java`, `ReceivingConstraintErrorMapping.java`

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

### 5. `aichat` (RAG Q&A & Knowledge Base)
Answers warehouse regulation questions via Spring AI `ChatClient` + `RetrievalAugmentationAdvisor` backed by PostgreSQL `pgvector` (`vector_store` table) and an OpenAI-compatible provider (`spring.ai.openai.base-url`).
- **Public boundary**: `.../aichat/package-info.java` (`@ApplicationModule`)
- **Web API (`/api/receiving-service/ai-chat/{version}`)**:
  - `POST /questions` (authenticated): `.../aichat/internal/api/AiChatController.java`
  - `POST /documents` (`ADMIN`, multipart Markdown): `.../aichat/internal/api/KnowledgeBaseController.java`
- **Application**: `.../aichat/internal/application/AiChatService.java`, `MarkdownIngestionService.java` (inserts new `ingestionId` batches first, cleans up on failure, then deletes prior chunks for same `source`)
- **Config & seed**: `.../aichat/internal/config/` (`AiChatConfiguration.java`, `AiChatProperties.java`, `KnowledgeBaseSeedProperties.java`), `.../aichat/internal/seed/KnowledgeBaseSeeder.java` (`@Profile("dev")`)

### 6. `security` (Session Auth & RBAC)
Stateful HTTP Session stored in Redis (`APP_SESSION`), CSRF cookie (`XSRF-TOKEN`, ignored only for `/api/auth/login`), `@EnableMethodSecurity`.
- **Public module API**: `.../security/Authority.java` (`WORKER`, `MANAGER`, `ADMIN`), `UserPrincipal.java`, `SecurityServiceAdapter.java` *(concrete `@Service`, not an interface port)*
- **Config**: `.../security/configuration/SecurityConfiguration.java`, `RedisSessionConfig.java`, `CorsProperties.java`, `SessionAuthenticationLoggingFilter.java`
- **Web & app (`/api/auth/login`)**: `.../security/internal/api/AuthController.java`, `application/AuthService.java`, `CredentialsUserDetailsService.java`
- **Domain & errors**: `.../security/internal/domain/Credentials.java`, `CredentialsRepository.java`, `exception/SecurityExceptionHandler.java`, `infrastructure/SecurityConstraintErrorMapping.java`

### 7. `user` (Profile & Registration, Layered)
Admin-only registration of managers/workers; creates `User` profile (`saveAndFlush` before BCrypt hashing) then delegates credential creation directly to `SecurityServiceAdapter`.
- **Web (`/api/users/managers`, `/api/users/workers`, `ADMIN`)**: `.../user/internal/api/UserController.java`
- **Service & domain**: `.../user/internal/application/UserService.java`, `domain/User.java`, `infrastructure/UserRepository.java`, `UserConstraintErrorMapping.java`
- **Dev bootstrap**: `.../user/internal/config/DevAdminInitializer.java` (`@Profile("dev")` seeds `user@example.com` / `string`)

### 8. `idempotency` (Redis POST Deduplication)
Dedicated module providing `X-Idempotency-Key` protection for `POST` endpoints (TTL `1m`, Redis prefix `idempotency:`).
- **Public exceptions**: `.../idempotency/MissingIdempotencyHeaderException.java`, `IdempotencyKeyConflictException.java`
- **Internals**: `.../idempotency/internal/` (`CachingFilter.java` at `Ordered.HIGHEST_PRECEDENCE`, `IdempotencyInterceptor.java`, `IdempotencyService.java`, `WebMvcConfig.java` excluding `/api/auth/login` and registering `config.RequestLoggingInterceptor`)

### 9. `common` (Shared Primitives & Cross-Cutting Handlers)
No `package-info.java` at root; exposes subpackages via `@NamedInterface`:
- **`.../common/model/`** (`@NamedInterface`): `AggregateRoot.java`, `CursorPageResponse.java`, `ReceivingMode.java`, `SkuQuantityDto.java`
- **`.../common/utils/`** (`@NamedInterface`): `CriteriaCursorUtils.java`, `CursorCodec.java`, `LikePatternUtils.java`, `PaginationUtils.java`
- **`.../common/dataintegrityexceptions/`** (`@NamedInterface`): `ConstraintErrorMapping.java`, `DatabaseErrorCode.java`, `DatabaseExceptionTranslator.java`
- **`.../common/fileutils/`** (`@NamedInterface`): `FileErrorCode.java`, `FileUtils.java`, `MarkdownDocumentParser.java`
- **Root**: `IdGenerator.java` (UUIDv7), `ValidationErrorCode.java`
- **Exception advice**: `.../common/exceptionhandling/JpaExceptionHandler.java`, `WebMvcExceptionHandler.java` (imports exceptions from `idempotency`)

### 10. `config`, `seed`, Resources & Tests
- **`config` (`@ApplicationModule(type = CLOSED)`)**: `ApplicationConfiguration.java`, `OpenApiConfig.java`, `VersioningConfiguration.java`, `RequestLoggingInterceptor.java`, `EventPublicationMaintenance.java` (ShedLock retry/cleanup), `ShedLockConf.java`
- **`seed`**: `DatabaseSeeder.java` (`@Profile("dev")` high-volume COPY seeder), `DevSeedProperties.java`
- **Liquibase migrations**: `src/main/resources/db/changelog/db.changelog-master.yaml` -> `modules/{aichat,asn,modulith-events,receiving-process,security,user}/` + `seed/` (single DB schema, no cross-module foreign keys)
- **Integration & architecture tests**: `src/test/java/com/waregang/receivingservice/test_utils/BaseIT.java` (Postgres + Redis Testcontainers), `modulith/ModularityTest.java`, `modulith/ModulithEventOutboxIT.java`, `e2e/FullReceivingProcessIT.java`

## Critical Invariants & Gotchas

1. **Idempotency on every `POST` except `/api/auth/login`**: `IdempotencyInterceptor` intercepts all `POST` `HandlerMethod`s not excluded in `idempotency.internal.WebMvcConfig` and rejects missing/blank `X-Idempotency-Key` (`400`) or in-flight duplicate keys (`409`). Account for this in controller tests and HTTP calls.
2. **JPA & CQRS**: `spring.jpa.open-in-view=false` and `ddl-auto=validate`. Schema changes require Liquibase changelogs. Read queries must project directly (JPQL / Criteria `cb.construct`) rather than loading JPA entities into mappers.
3. **Domain events & outbox**: Uses `spring-modulith-events-jdbc` (`republish-outstanding-events-on-restart: false`, retried by `EventPublicationMaintenance` with ShedLock). `receivingprocess` aggregates buffer events via `common.model.AggregateRoot.registerEvent(...)` and services publish via `pullDomainEvents()`. `ClosedGoodsReceiptEvent` and `WorkerSessionClosedEvent` read immutable state guaranteed by pessimistic locks in `closeReceiving` / `joinReceiving` / session scanning.
4. **Module encapsulation & known debt**: Do not import another module's `internal.*` packages (`ModularityTest` enforces boundaries). Cross-module calls go through module-root ports/APIs/events or `@NamedInterface` packages. Keep in mind: `common -> idempotency -> config` currently forms a small utility chain; `AdvancedShippingNoticeJpa.close()` is not idempotent yet (relevant if ever switched from sync call to `ClosedGoodsReceiptEvent`). Event listeners use `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` so outbound port calls run outside DB transactions.
