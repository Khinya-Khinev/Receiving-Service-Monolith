# Отчёт аудита бэкенда `receiving-service`

Дата аудита: `2026-12-29`
Режим: read-only (код проекта не изменялся; фронтенд-код не анализировался; мелкие расхождения в `docs/regulation/*` намеренно исключены).

> **Статус в ворктри `receiving-service-bugfix` (`bug-fix`, от `78710af`, обновлено 2026-12-30)**
>
> - **Решено и закоммичено:** `C-1`/`C-1b`, `C-2`, `C-3`, `C-4`, `C-5`, `M-1`..`M-4`, `M-6`..`M-15`, `M-17`..`M-28`, `M-30`, `M-32`, `M-35`, `M-37`, `M-40` (`CachedBodyHttpServletRequest` удалён в `74f5df0`, `SessionCookieProperties` в `@ConfigurationProperties`).
> - **Частично решено (нужны добивки):** `M-5` (`904ed54`, `d02f8eb` — `AuthenticationRequest` уже с `@Size`), `M-31` (`166b38e`).
> - **Скипнуто / неактуально для пет-проекта:** `M-29` (dedup-таблица), `M-33` (коммит `@Fallback` убран), `M-34`.
> > - **Требует твоего решения / не трогал:** `M-16`, `M-25`, `M-34`, `M-36`, `M-38`, `M-39`, `M-41`, `M-42`, `M-43` и раздел `MINOR`.
> - **Репродукционные тесты `Audit*.java`:** лежат **незакоммиченными** в `src/test/` для ревью (плюс unstaged `D issue.md`).
>
> **Сводка по статусам (`C-*` и `M-*`):**
>
> | ID | Статус | Коммит | Комментарий / что осталось |
> |---|---|---|---|
> | `C-1` / `C-1b` | ✅ Решено | `8a15bf3` | Включён Spring Session Redis + `GenericJacksonJsonRedisSerializer` с `SecurityJacksonModules` и allowlist (`BasicPolymorphicTypeValidator`) |
> | `C-2` | ✅ Решено | `261101f` | Добавлен `CsrfCookieFilter` после `CsrfFilter`, кука `XSRF-TOKEN` выставляется на `GET` и на `POST /api/auth/login` |
> | `C-3` | ✅ Решено | `9ac03df`, `745d594` | Скоуп ключа `sha256(principal):METHOD:sha256(uri+key)`; `CachedBodyHttpServletRequest` и проверка хеша тела полностью удалены по решению при ревью |
> | `C-4` | ✅ Решено | `ce36602` | `lockToken` (UUID) + атомарные Lua-скрипты `releaseLock`/`storeResponse` + раздельные TTL (`2m` lock / `15m` cache) |
> | `C-5` | ✅ Решено | `e105fce`, `1dfdde7` | `changeSessionId()` и перевыпуск `XSRF-TOKEN` на `POST /api/auth/login`; настройки куки вынесены в `SessionCookieProperties` |
> | `M-1` | ✅ Решено | `cb710c1` | `DEBUG`-логгеры в `<springProfile name="dev,local">`, мёртвый `org.flywaydb` удалён |
> | `M-2` | ✅ Решено | `baaa1a4` | Разрешены `GET /actuator/health`, `/error`, и `POST` ограничен для `/api/auth/login` (`healthcheck` в compose — отдельно) |
> | `M-3` | ✅ Решено | `baaa1a4` | Logout чистит `XSRF-TOKEN` (`saveToken(null, ...)`) и ставит `SameSite=Lax` на очищаемую `APP_SESSION` |
> | `M-4` | ✅ Решено | `baaa1a4` | `SameSite=Lax` на `CookieCsrfTokenRepository` + отдельный `error_code: "CSRF_INVALID"` для `CsrfException` |
> | `M-5` | ✅ Решено | `904ed54`, `d02f8eb`, `0ca21fc` | Нормализация `email`, `@Size`/`password 8..72`, `lower(email)` unique-индексы на `users`/`credentials`, колонки `enabled`/`locked` + `UserDetails` методы (rate limit на `/login` — отдельно в `feat`) |
> | `M-6` | ✅ Решено | `baaa1a4` | `exposedHeaders: ["X-Idempotency-Replayed"]`, `@Validated` + проверка `*` + `allowCredentials=true` в `CorsProperties`, default `CORS_ALLOW_CREDENTIALS:true` в `application-prod.yaml` |
> | `M-7` | ✅ Решено | `baaa1a4` | `@Valid` на `AuthenticationRequest` в `AuthController.login`, `@Transactional` убран с `AuthService.authenticate` |
> | `M-8` | ✅ Решено | `9c73a44` | `X-Idempotency-Key` (`required=true`) только на `POST` вне исключений, описан `X-XSRF-TOKEN` |
> | `M-9` | ✅ Решено | `10c1943` | UTF-8 по умолчанию при чтении/записи кэша ответа (без порчи кириллицы через Tomcat `ISO-8859-1`) |
> | `M-10` | ✅ Решено | `10c1943` | `trim()`, лимит длины `<= 128`, allowlist `[A-Za-z0-9._:-]+`, лимит кэшируемого тела `<= 1 MB` |
> | `M-11` | ✅ Решено | `10c1943` | `try/catch` вокруг `storeResponse`/`releaseLock` в `afterCompletion` + `503` на `RedisConnectionFailureException` в `WebMvcExceptionHandler` |
> | `M-12` | ✅ Решено | `10c1943` | Заголовок `X-Idempotency-Replayed: true` + повторный `getResponse` при неудачном `acquireLock` (вместо ложного `409`) |
> | `M-13` | ✅ Решено | `a91d8dd` | `.detail(...)` выставляется через `ProblemBuilder`, не отбрасывается `RESERVED_KEYS` |
> | `M-14` | ✅ Решено | `a91d8dd` | `rawConstraintName` больше не утекает клиенту |
> | `M-15` | ✅ Решено | `a91d8dd` | Добавлены хэндлеры lock/timeout исключений и классификация ошибок в `JpaExceptionHandler` / `DatabaseExceptionTranslator` |
> | `M-16` | ✅ Решено | starter `1.0.1` | В `exception-handling-spring-boot-starter:1.0.1` (уже в `pom.xml`) добавлены 8 WebMVC-хэндлеров и `@Order(HIGHEST_PRECEDENCE + 10)` (`-2147483638`) |
> | `M-17` | ✅ Решено | `b13bc12`, `02c56ff` | Поддержка nullable keyset-курсоров в `CursorCodec` и `CriteriaCursorUtils` + обновлены тесты |
> | `M-18` | ✅ Решено | `b13bc12` | `ignoreCase` включён в `canonicalSort` (HMAC-подпись курсора не добавлялась — если нужна, решить отдельно) |
> | `M-19` | ✅ Решено | `08c3096` | `CreateUnitRequest.type` валидируется (`DEFAULT\|PALLET\|BOX`) и сохраняется в `HandlingUnitJpa` |
> | `M-20` | ✅ Решено | `617881e` | Снято `@Past` с `from_date` в `GET /asns/{2\|3}/search` |
> | `M-21` | ✅ Решено | `2485942` | `@NotNull` на элементах списков и проверка дубликатов `lpn` в `AsnRequestValidator` |
> | `M-22` | ✅ Решено | `166b38e`, `d02f8eb` | Запрещён `/` в LPN (ASN DTO + `WorkerReceivingSessionJpa`), `handling_units.path` и `worker_receiving_sessions.current_unit_lpn_path` переведены на `TEXT` (Liquibase), добавлены `@Size` в `CreateAsnRequest`, `CreateUnitRequest`, `CreateContentRequest`, `StartReceivingRequest`, `AuthenticationRequest` |
> | `M-23` | ✅ Решено | `ec98478`, `288e655` | Fail-closed `hasWarehouseId` (`cb.disjunction()`) в обоих поисковых модулях |
> | `M-24` | ✅ Решено | `617881e` | `403` при несовпадении склада в ASN (`AsnErrorCode`) |
> | `M-25` | ✅ Решено | `d02f8eb` | Глобальный `uq_handling_units_lpn` заменён на составной `uq_handling_units_asn_lpn (asn_id, lpn)` (Liquibase + `HandlingUnitJpa` + `AsnConstraintErrorMapping`) |
> | `M-26` | ✅ Решено | `b5d1136` | `AdvancedShippingNoticeJpa.close()` сделан идемпотентным |
> | `M-27` | ✅ Решено | `ab79238` | `GET /validations/lpn/{lpn}` и `/sku/{sku}` возвращают реальный JSON DTO вместо пустого тела |
> | `M-28` | ✅ Решено | `85918f8`, `328ea8a` | Таблица `event_publication_dlq` (`id`, `event_type`, `listener_id`, `payload`, `moved_at`) + атомарный PostgreSQL CTE перенос отравленных событий (`status = 'FAILED'` и `completion_attempts >= 5`) |
> | `M-29` | ⏭ Скипнуто | `166b38e` | `completedAt` в `WorkerSessionClosedEvent` уже сохранён; inbox/dedup-таблица скипнута для пет-проекта |
> | `M-30` | ✅ Решено | `7f6610a` | Нормализация регистра/пробелов SKU и merge дубликатов через `Long::sum` в `DiscrepanciesReportService` |
> | `M-31` | ✅ Решено | `166b38e`, `e4b4493` | Пропуск пустых сессий в `putaway` + проверка существования и статуса `COMPLETED`/`CLOSED` в `ReceivingQueryService` |
> | `M-32` | ✅ Решено | `ff32199` | Детекция orphan/cyclic HU вместо тихой потери в `ReceivingQueryService` |
> | `M-33` | ⏭ Убрано | — | Коммит `@Fallback` удалён — стабы оставлены как есть для простоты пет-проекта |
> | `M-34` | ⏭ Скипнуто | — | Решено не тратить время на отдельные unit-тесты для стабов `putaway`/`discrepanciesreport` |
> | `M-35` | ✅ Решено | `ef32afc`, `ee84cc1` | `ReentrantLock[64]` заменён на `TransactionOperations` + `SELECT pg_advisory_xact_lock(hashtext(?))` (работает на любом числе инстансов; проверено конкурентным `MarkdownIngestionIT`) |
> | `M-36` | 🔍 Не трогал | — | Маппинг ошибок OpenAI SDK, явные `timeout`/`max-retries`/`max-tokens`, rate limit |
> | `M-37` | ✅ Решено | `ef32afc` | `FileUtils.sanitizeFilename(...)` внутри `ingestBytes` и `KnowledgeBaseSeeder` |
> | `M-38` | 🔍 Не трогал | — | `max-request-size`/`client_max_body_size` и `proxy_read_timeout` в nginx/YAML |
> | `M-39` | 🔍 Не трогал | — | Разделители контекста/вопроса и защита system prompt от prompt injection |
> | `M-40` | ✅ Решено | `66e23c7` | `users.id == credentials.id` при регистрации и в `DatabaseSeeder` (интерфейс-порт вместо `SecurityServiceAdapter` не выносился) |
> | `M-41` | 🔍 Не трогал | — | Архитектурный рефакторинг цепочки `common -> idempotency -> config` и `package-info.java` |
> | `M-42` | 🔍 Не трогал | — | Осознанный компромисс монолита (`closeAsn` теперь идемпотентен после `M-26`, можно позже перевести на событие) |
> | `M-43` | 🔍 Не трогал | — | Актуализация `docs/*.excalidraw.png`, `api-versioning.md`, `frontend-api-rework-guide.md` |

---

## Краткое резюме

| Уровень | Уникальных находок | Суть |
|---|---:|---|
| **CRITICAL** | **5** | Блокеры реального auth/CSRF/Redis в dev/prod, обход `@PreAuthorize` и утечка ответов через глобальный `X-Idempotency-Key`, гонка локов на медленных эндпоинтах, отсутствие session fixation / CSRF rotation |
| **MEDIUM** | **43** | Баги API-контрактов для фронтенда (`type` в ASN игнорируется, `@Past` на `from_date`, пустое тело на `/validations/*`, `500` на `null` в курсорах, `RESERVED_KEYS` отбрасывает `detail`, дрейф `OpenApiConfig`), гонки/идемпотентность RAG и outbox, `DEBUG`-логи в `prod`, отсутствие `email`-нормализации и политики паролей, рассинхрон `users.id` ↔ `credentials.id`, fail-open фильтры по складу, расхождения диаграмм/доков |
| **MINOR** | **40+** | Несогласованность URL/кодов/имён полей DTO, отсутствующие ключи `messages.properties`, недостающие DB `CHECK`/FK/индексы, граничные случаи парсинга Markdown/курсоров, мелкий техдолг, устаревшие доки и пробелы тестов |

### Покрытие аудита

Проверены все 11 модулей, ресурсы/Liquibase, инфраструктурные конфиги (`compose*.yaml`, `nginx/`, `Dockerfile_ci`, `pom.xml`, `.env.example`), диаграммы и документация в `docs/`:
- `advancedshippingnotice`, `receivingprocess`, `discrepanciesreport`, `putaway`, `aichat`, `security`, `user`, `idempotency`, `common`, `config`, `seed`
- Межмодульные взаимодействия, границы Spring Modulith, `docs/*.excalidraw.png`, `docs/frontend/frontend.png`, `docs/*.md`, `README.md`, `issue.md`
- Ключевые критические и спорные находки дополнительно перепроверены независимым верификатором по исходникам и байткоду установленных JAR (`spring-data-redis-4.2.1`, `spring-session-data-redis-4.2.0`, `spring-security-web-7.2.1`, `spring-web-7.1.1`, `exception-handling-spring-boot-starter-0.0.1`).

### Что снято при верификации / перекрёстной проверке

- **Ложное срабатывание (не является багом):** утверждение, что `PathApiVersionResolver` отвергает `/v2/` и принимает только `/2/`. Проверка байткода `SemanticApiVersionParser` подтвердила, что `parseVersion` вызывает `skipNonDigits()`, поэтому и `/2/`, и `/v2/` резолвятся в `Version(2, 0, 0)` (аналогично `/3/` и `/v3/`). Расхождение `/v2` vs `/2` в доках оставлено лишь как `MINOR`-замечание о стиле.
- **Намеренное поведение (не является багом):** различие `@PreAuthorize` на `GoodsReceiptController.java:143-144` vs `161-162` (`v2 GET /{receipt-id}/received-units` — только `MANAGER`, `v3` — `MANAGER` или `WORKER`) явно закреплено в `GoodsReceiptControllerIT.java:156-175`. Упомянуто только в контексте неполноты `docs/api-versioning.md`.

---

## Топ проблем для фронтенд-интеграции (быстрая сводка)

| Приоритет | Проблема | Эндпоинт / механизм |
|---|---|---|
| CRITICAL | После `POST /api/auth/login` все запросы получают `401` на реальном Redis | `RedisSessionConfig` |
| CRITICAL | `XSRF-TOKEN` cookie не выдаётся после логина и `GET /api/auth/me` → `403` на всех `POST` (вкл. `logout`) | `SecurityConfiguration` / `AuthController` |
| CRITICAL | Одинаковый `X-Idempotency-Key` у разных пользователей/эндпоинтов возвращает чужой ответ | `IdempotencyService` / `IdempotencyInterceptor` |
| MEDIUM | `GET /validations/lpn/{lpn}` и `/sku/{sku}` возвращают пустое тело при `200 OK` (объявлен JSON DTO) | `ReceivingProcessController` |
| MEDIUM | `CreateUnitRequest.type` полностью игнорируется (всё сохраняется как `DEFAULT`) → фильтр `?type=PALLET|BOX` всегда пустой | `POST /asns/{v}`, `GET /asns/3/{id}/handling-units` |
| MEDIUM | `@Past` на `from_date` блокирует поиск будущих ожидаемых поставок (`400`) | `GET /asns/{2|3}/search` |
| MEDIUM | `OpenApiConfig` врёт про `X-Idempotency-Key` (`required: false` на всём), не описывает `X-XSRF-TOKEN`, вешает `sessionAuth` на `/login` | OpenAPI / Swagger |
| MEDIUM | Курсорная пагинация v3 падает с `500` на `NULL` в `gateNumber` или `expected_arrival_date` | `GET /goods-receipts/3`, `GET /asns/3/search` |
| MEDIUM | Разные форматы `ProblemDetail` (`error_code`/`timestamp` есть не везде), пропадает `"detail"` в DB-ошибках | `WebMvcExceptionHandler` / `JpaExceptionHandler` |
| MEDIUM | Кириллица в кэшированных ответах `POST` подвержена порче кодировки UTF-8 ↔ ISO-8859-1 | `IdempotencyInterceptor` |
| MEDIUM | `403 ACCESS_DENIED` не отличает отсутствие/протухание CSRF-токена от нехватки прав; `POST /logout` не чистит `XSRF-TOKEN` | `SecurityConfiguration` / `AuthController` |
| MEDIUM | Строки `> 255` символов дают `409 Conflict` вместо `400 Bad Request` | `CreateAsnRequest`, `RegisterUserRequest` |

---

## CRITICAL (критические ошибки)

### C-1. `RedisSessionConfig` ломает десериализацию `SecurityContext` из Redis (все запросы после логина → `401`) ✅ `[РЕШЕНО: 8a15bf3]`
- **Модуль:** `security` *(подтверждено верификатором)*
- **Где:**
  - `src/main/java/com/waregang/receivingservice/security/configuration/RedisSessionConfig.java:12-15` (`springSessionDefaultRedisSerializer`)
  - `src/main/java/com/waregang/receivingservice/security/UserPrincipal.java:8-14`
  - `src/main/java/com/waregang/receivingservice/security/internal/application/AuthService.java:44-49`
- **Доказательство:** `AbstractRedisHttpSessionConfiguration` подхватывает бин `springSessionDefaultRedisSerializer`. В него передаётся дефолтный `tools.jackson.databind.ObjectMapper` Spring Boot 4 **без** default typing и **без** `SecurityJacksonModules` (кастомного `ObjectMapper`/`JsonMapper` в `src/main/java` нет). По байткоду `GenericJacksonJsonRedisSerializer$TypeResolver.resolveType` при отсутствии type hint выполняется десериализация в `Object.class` (`LinkedHashMap` вместо `SecurityContextImpl` / `UsernamePasswordAuthenticationToken` / `UserPrincipal` / `Set.copyOf(...)`). Затем `HttpSessionSecurityContextRepository` видит `!(obj instanceof SecurityContext)` и возвращает `null`. `AuthSessionFlowIT` не ловит баг, потому что использует `MockMvcTester` + `MockHttpSession`.
- **Влияние:** В dev/prod с реальным Redis после успешного `POST /api/auth/login` каждый следующий защищённый запрос считается неаутентифицированным (`401`).
- **Фикс:** Собрать отдельный `JsonMapper` для `springSessionDefaultRedisSerializer` с `SecurityJacksonModules.getModules(...)` (либо `GenericJacksonJsonRedisSerializer` с default typing и allowlist `BasicPolymorphicTypeValidator` для `UserPrincipal`, классов Spring Security и immutable collections). Добавить IT на реальном HTTP-стеке (`RANDOM_PORT` + Redis).

### C-2. Cookie `XSRF-TOKEN` никогда не выставляется после логина и на `GET`-запросах ✅ `[РЕШЕНО: 261101f]`
- **Модуль:** `security` *(подтверждено верификатором)*
- **Где:**
  - `src/main/java/com/waregang/receivingservice/security/configuration/SecurityConfiguration.java:56-60` (`securityFilterChain`)
  - `src/main/java/com/waregang/receivingservice/security/internal/api/AuthController.java:44-68` (`login`, `me`)
- **Доказательство:** В `spring-security-web-7.2.1` `CsrfFilter.doFilterInternal` регистрирует отложенный `SupplierCsrfToken`, но `CsrfTokenRequestAttributeHandler.handle` не вызывает `.get()`. Для `GET` CSRF-проверка не запускается, а `POST /api/auth/login` исключён через `.ignoringRequestMatchers("/api/auth/login")`. В `src/main/java` нет ни `CsrfCookieFilter`, ни вызовов `CsrfToken.getToken()`, ни `CsrfAuthenticationStrategy`. `AuthSessionFlowIT.java:104,132` маскирует проблему через `.with(csrf())`.
- **Влияние:** Реальный браузерный/SPA-клиент после логина и `GET /api/auth/me` не получает `XSRF-TOKEN` cookie и получает `403 ACCESS_DENIED` на все последующие `POST`-запросы, включая `POST /api/auth/logout`.
- **Фикс:** Добавить `OncePerRequestFilter` после `CsrfFilter`, вызывающий `csrfToken.getToken()` (и/или `CsrfAuthenticationStrategy` при логине), и проверить реальным HTTP-тестом без `.with(csrf())`.

### C-3. Глобальный `X-Idempotency-Key` без привязки к пользователю, эндпоинту и телу запроса → утечка ответов и обход `@PreAuthorize` ✅ `[РЕШЕНО: 9ac03df, 745d594]`
- **Модуль:** `idempotency` *(подтверждено верификатором)*
- **Где:**
  - `src/main/java/com/waregang/receivingservice/idempotency/internal/IdempotencyService.java:73-75` (`prefixedKey`)
  - `src/main/java/com/waregang/receivingservice/idempotency/internal/IdempotencyInterceptor.java:79-108` (`preHandle`)
- **Доказательство:** Ключ формируется как `"idempotency:" + key` без `userId`, `warehouseId`, HTTP-метода, URI и SHA-256 хеша тела запроса. `preHandle` отдаёт закэшированный `2xx` ответ и возвращает `false` **до** контроллера и **до** AOP-проверки `@PreAuthorize`.
- **Влияние:** Пользователь B (другой склад или ниже роль, например `WORKER`) с тем же `X-Idempotency-Key` получит закэшированный ответ пользователя A (`ADMIN`/`MANAGER`) в обход `@PreAuthorize`. Повтор ключа на другом `POST`-эндпоинте (например `POST /questions` ↔ `POST /documents`) или с другим JSON-телом молча вернёт старый несовместимый ответ вместо `422`/`409`.
- **Фикс:** Скоупить ключ как `idempotency:{principalId}:{method}:{normalizedUri}:{key}` и хранить `requestBodyHash` (SHA-256), возвращая `422 Unprocessable Entity` / `409 Conflict` при несовпадении fingerprint.

### C-4. Отсутствие ownership-токена блокировки в `IdempotencyService` + TTL `1m` на медленных эндпоинтах ✅ `[РЕШЕНО: ce36602]`
- **Модуль:** `idempotency`, затронут `aichat` *(подтверждено верификатором)*
- **Где:**
  - `src/main/java/com/waregang/receivingservice/idempotency/internal/IdempotencyService.java:19,21,29-48` (`KEY_EXPIRATION`, `LOCKED_VALUE`, `tryLock`, `storeResponse`, `releaseLock`)
  - `src/main/java/com/waregang/receivingservice/idempotency/internal/WebMvcConfig.java:38-39`
- **Доказательство:** `tryLock` пишет константу `"LOCKED"` с `Duration.ofMinutes(1)`. `storeResponse` делает слепой `set(...)`, а `releaseLock` — слепой `delete(...)` без проверки владельца (нет Lua compare-and-set / compare-and-delete). Медленные эндпоинты `POST /api/receiving-service/ai-chat/{v}/questions` (вызов LLM, дефолт Spring AI `timeout=60s`, `maxRetries=3`) и `/documents` (multipart до 8MB + последовательные батчи эмбеддингов) не исключены из `WebMvcConfig`.
- **Влияние:** Если запрос R1 идёт дольше 60 с, лок истекает, повтор R2 берёт новый лок и выполняет операцию второй раз, а завершение R1 удаляет лок R2 (при ошибке) или перезаписывает его (при успехе), открывая окно для параллельного R3.
- **Фикс:** Выдавать уникальный `lockToken` (UUID) на запрос; делать `releaseLock` и `storeResponse` через Redis Lua-скрипты с проверкой `lockToken`. Разделить TTL лока (или продление) и TTL кэша ответа (например 10–60 мин).

### C-5. Отсутствие защиты от session fixation и ротации CSRF-токена при логине ✅ `[РЕШЕНО: e105fce, 1dfdde7]`
- **Модуль:** `security` *(подтверждено верификатором; верификатор отмечает частичное смягчение через `HttpOnly; Secure; SameSite=Lax`, но оценивает как серьёзный `HIGH`/`CRITICAL` пробел)*
- **Где:** `src/main/java/com/waregang/receivingservice/security/internal/api/AuthController.java:44-63` (`login`)
- **Доказательство:** `login` вручную сохраняет `SecurityContext` через `securityContextRepository.saveContext(...)`, минуя `AbstractAuthenticationProcessingFilter` и `SessionAuthenticationStrategy`. В `src/main/java` нет вызовов `changeSessionId()` или `CsrfAuthenticationStrategy`.
- **Влияние:** Если до логина у клиента уже была сессия, после входа её `APP_SESSION` ID и CSRF-токен не ротируются (уязвимость session fixation).
- **Фикс:** Вызывать `servletRequest.changeSessionId()` (при наличии сессии) и `CsrfAuthenticationStrategy` перед `saveContext(...)` (либо использовать стандартный Spring Security фильтр/стратегию).

---

## MEDIUM (средние ошибки)

### Безопасность, конфигурация, инфраструктура

#### M-1. `logback-spring.xml` оставляет `DEBUG` активным в `prod` для Spring Security, Web, Hibernate SQL и транзакций ✅ `[РЕШЕНО: cb710c1]`
- **Модули:** `config`, `security` *(подтверждено верификатором)*
- **Где:** `src/main/resources/logback-spring.xml:15-20`, `src/main/resources/application-prod.yaml:16-21`, `src/main/java/com/waregang/receivingservice/config/RequestLoggingInterceptor.java:13-33`
- **Суть:** `logback-spring.xml` без `<springProfile>` включает `DEBUG` для `com.waregang`, `org.springframework.web`, `org.springframework.security`, `org.hibernate.SQL`, `org.springframework.transaction`, `org.flywaydb` (мёртвый логгер — используется Liquibase). В `application-prod.yaml` переопределены только `root: warn` и `com.waregang: info` — остальные 5 логгеров остаются `DEBUG` в `prod`. Кроме того, `logging.pattern.console` (`[%X{receiptId}]`) игнорируется из-за `<pattern>` в `logback-spring.xml`, а `RequestLoggingInterceptor` кладёт в MDC `requestId`.
- **Фикс:** Обернуть `DEBUG`-логгеры в `<springProfile name="dev">`, убрать `org.flywaydb`, согласовать `%X{requestId}`.

#### M-2. `/actuator/health` и `/error` закрыты авторизацией; у `receiving-service` нет `healthcheck` в compose ✅ `[РЕШЕНО: baaa1a4]`
- **Модули:** `security`, `config`
- **Где:** `SecurityConfiguration.java:64-68`, `compose.yaml:21-22,63-83`, `compose.local.yaml:13-14,48-69`, `pom.xml:109-112`
- **Суть:** `/actuator/health` попадает под `.anyRequest().authenticated()` → `401`. Внутренние диспатчи на `/error` для неаутентифицированных клиентов могут маскировать реальный HTTP-статус под `401`. В compose у `receiving-service` нет `healthcheck`, а `frontend` стартует без `condition: service_healthy`.
- **Фикс:** Разрешить `/error` и `/actuator/health` (без деталей или на отдельном `management.server.port`), добавить `healthcheck` и `condition: service_healthy`.

#### M-3. `POST /api/auth/logout` не очищает `XSRF-TOKEN` и теряет `SameSite` на `APP_SESSION` ✅ `[РЕШЕНО: baaa1a4]`
- **Модуль:** `security`
- **Где:** `src/main/java/com/waregang/receivingservice/security/internal/api/AuthController.java:36,70-89`
- **Суть:** `SecurityContextLogoutHandler` используется без `CsrfLogoutHandler` (`XSRF-TOKEN` остаётся в браузере). При очистке `APP_SESSION` в `ResponseCookie` не передаётся `sameSite` из `application.yaml:101`.
- **Фикс:** Передавать `sameSite` в очищающий cookie и вызывать `CsrfLogoutHandler`.

#### M-4. У `CookieCsrfTokenRepository` нет `SameSite`, и CSRF-ошибка неотличима от RBAC `403` ✅ `[РЕШЕНО: baaa1a4]`
- **Модуль:** `security`
- **Где:** `src/main/java/com/waregang/receivingservice/security/configuration/SecurityConfiguration.java:56-60,69-71`
- **Суть:** По умолчанию `CookieCsrfTokenRepository` не задаёт `SameSite=Lax`. `DefaultAccessDeniedHandler` отдаёт одинаковый `403 ACCESS_DENIED` и на `CsrfException`, и на нехватку прав — фронт не понимает, когда нужно обновить CSRF-токен.
- **Фикс:** Добавить `setCookieCustomizer(c -> c.sameSite("Lax"))` и отдельный error code (например `CSRF_INVALID`) для `CsrfException`.

#### M-5. Отсутствуют нормализация `email`, политика паролей, `enabled`/`locked` и brute-force защита ⚠️ `[ЧАСТИЧНО: 66e23c7]`
- **Модули:** `user`, `security`
- **Где:** `RegisterUserRequest.java:6-19`, `AuthenticationRequest.java:6-13`, `UserService.java:43,57-64`, `User.java:24-39`, `SecurityServiceAdapter.java:21-28`, `CredentialsUserDetailsService.java:21-28`, `Credentials.java:17-51`, `001-users.yaml:16-27`, `001-credentials.yaml:6-32`
- **Суть:**
  - `email` нигде не приводится к `trim().toLowerCase(Locale.ROOT)`; `uq_users_email` и `uq_credentials_email` регистрозависимы → возможны дубликаты `John@x.com` / `john@x.com` и сбои входа.
  - В `RegisterUserRequest` нет `@Size(max = 255)` для `nickname`/`warehouseId` и `@Size(max = 254)` для `email` → строки >255 символов дают `22001` → `409 Conflict` вместо `400`.
  - У `password` только `@NotBlank` (нет минимальной длины и защиты от лимита BCrypt 72 байта).
  - `SecurityServiceAdapter.registerCredentials` не проверяет непустой `authorities` и non-blank `rawPassword`.
  - Нет колонок `enabled`/`locked` (невозможно отозвать аккаунт) и нет rate limiting на `/api/auth/login` (риск перебора и DoS по CPU через BCrypt).
- **Фикс:** Нормализовать `email` + функциональный unique index `lower(email)` (или `citext`), добавить `@Size` и политику паролей, добавить флаг блокировки и rate limiting на `/api/auth/login`.

#### M-6. CORS: нет `exposedHeaders`, опасный default `allow-credentials: false` в prod, нет валидации `CorsProperties` ✅ `[РЕШЕНО: baaa1a4]`
- **Модуль:** `security`
- **Где:** `SecurityConfiguration.java:78-90`, `CorsProperties.java:10-20`, `src/main/resources/application-prod.yaml:2-8`
- **Суть:** В `application-prod.yaml` дефолт `CORS_ALLOW_CREDENTIALS:false` (в `.env.example` — `true`). При забытой переменной cross-origin cookies перестанут отправляться. `setExposedHeaders` не задан (фронт не увидит кастомные заголовки при cross-origin, включая будущий `X-Idempotency-Replayed`). На `CorsProperties` нет `@Validated` и проверки конфликта `allowCredentials=true` + `"*"`.
- **Фикс:** Задать `exposedHeaders`, убрать небезопасный default (или выровнять), добавить `@Validated` + startup-проверку.

#### M-7. Отсутствует `@Valid` на `AuthenticationRequest` в `AuthController.login` и лишняя write-транзакция вокруг `BCrypt` ✅ `[РЕШЕНО: baaa1a4]`
- **Модуль:** `security`
- **Где:** `AuthController.java:46`, `AuthService.java:23,27-35`
- **Суть:** Валидация срабатывает через `@Validated` на сервисе (`ConstraintViolationException`), минуя MVC `MethodArgumentNotValidException`. `@Transactional` (read-write) на `authenticate` удерживает Hikari-соединение всё время CPU-ёмкого `BCrypt`.
- **Фикс:** Добавить `@Valid` в контроллер, убрать `@Transactional` с `AuthService.authenticate` (`CredentialsUserDetailsService` уже `readOnly = true`).

#### M-8. Рассинхрон `OpenApiConfig` с реальными требованиями Security, CSRF и Idempotency ✅ `[РЕШЕНО: 9c73a44]`
- **Модули:** `config`, `idempotency`, `arch-interop`
- **Где:** `src/main/java/com/waregang/receivingservice/config/OpenApiConfig.java:16-41`
- **Суть:** `X-Idempotency-Key` навешивается с `.required(false)` на **все** операции (вкл. `GET`, `/login`, `/logout`), хотя для остальных `POST` он обязателен (`400`). Глобальный `SecurityRequirement("sessionAuth")` стоит даже на `permitAll()` `/api/auth/login`. `X-XSRF-TOKEN` в OpenAPI вообще не описан.
- **Фикс:** Добавлять `X-Idempotency-Key` (`required(true)`) только на `POST` вне исключений, описать `X-XSRF-TOKEN` и снять `sessionAuth` с `/api/auth/login`.

---

### `idempotency` и `common` (ошибки, курсоры, кодировки)

#### M-9. Порча кодировки UTF-8 ↔ ISO-8859-1 при кэшировании и реплее JSON без явного `charset` ✅ `[РЕШЕНО: 10c1943]`
- **Модуль:** `idempotency`
- **Где:** `IdempotencyInterceptor.java:141,160-173`, `CachedIdempotencyResponse.java:8-12`
- **Суть:** Ответ хранится как `String body`, а `response.getCharacterEncoding()` в Tomcat при записи JSON через Jackson без явного `setCharacterEncoding` возвращает `"ISO-8859-1"` → кириллица (`ai-chat`, `vendorName`) искажается (mojibake). В `IdempotencyInterceptorTest.java:187` баг скрыт ручным `setCharacterEncoding("UTF-8")`.
- **Фикс:** Хранить сырые `byte[]` и писать их в `response.getOutputStream()` с сохранением исходного `Content-Type`.

#### M-10. Нет валидации `X-Idempotency-Key` (длина, trim, символы, log injection) и лимита размера тела кэша ✅ `[РЕШЕНО: 10c1943]`
- **Модуль:** `idempotency`
- **Где:** `IdempotencyInterceptor.java:79-83,89,94,104,135,141-146`, `CachingFilter.java:40`
- **Суть:** Проверяется только `isBlank()`. Нет `.trim()`, лимита длины и алфавита (возможны CRLF log injection, `"abc"` != `" abc "`). Размер `getContentAsByteArray()` не ограничен перед записью в Redis.
- **Фикс:** `.trim()`, лимит длины (например `<= 128`) и допустимых символов, санитизация в логах, ограничение размера кэшируемого тела (например `<= 1 MB`).

#### M-11. Необработанный сбой Redis в `afterCompletion` превращает закоммиченный `2xx` в ошибку и лочит ключ ✅ `[РЕШЕНО: 10c1943]`
- **Модуль:** `idempotency`
- **Где:** `IdempotencyInterceptor.java:144`, `IdempotencyService.java:29-71`, `WebMvcExceptionHandler.java:14-33`
- **Суть:** `storeResponse` в `afterCompletion` не обёрнут в `try/catch`. Если Redis мигнёт после коммита транзакции БД, клиент получит ошибку, а ключ останется `LOCKED` на 60 с (`409` на ретрае). Также `DataAccessException`/`RedisConnectionFailureException` нигде не мапятся (например в `503`).
- **Фикс:** Обернуть `storeResponse`/`releaseLock` в `afterCompletion` в `try/catch` (при сбое `storeResponse` пытаться удалить лок) и добавить маппинг недоступности Redis в `503`.

#### M-12. Неполный контракт реплея: нет `X-Idempotency-Replayed`, не сохраняются заголовки ответа (`Location` и др.), гонка `getResponse`→`tryLock` ✅ `[РЕШЕНО: 10c1943]`
- **Модуль:** `idempotency`
- **Где:** `CachedIdempotencyResponse.java:8-12`, `IdempotencyInterceptor.java:103-106,149-168`
- **Суть:** Сохраняются только `(status, contentType, body)`. Если R1 записал ответ между `getResponse` (miss) и `tryLock` (`false`) у R2, R2 получает ложный `409` вместо готового кэша.
- **Фикс:** Выставлять `X-Idempotency-Replayed: true`, сохранять whitelist заголовков (`Location`, `ETag`), делать повторный `getResponse` при `tryLock() == false`.

#### M-13. Поле `"detail"` молча отбрасывается `ProblemDetailResponse.RESERVED_KEYS` ✅ `[РЕШЕНО: a91d8dd]`
- **Модуль:** `common` *(подтверждено верификатором)*
- **Где:** `DatabaseExceptionTranslator.java:48-49`, `JpaExceptionHandler.java:45-46,56-58`
- **Суть:** `ProblemDetailResponse.RESERVED_KEYS` содержит `"detail"`. Вызов `.with("detail", "Database operation failed")` при копировании через `.withAll(...)` тихо игнорируется — fallback-ошибки БД приходят без поля `detail`. `JpaExceptionHandlerTest.java:58-62` это не проверяет.
- **Фикс:** Выставлять через `.detail("Database operation failed")` в `ProblemBuilder`.

#### M-14. Утечка внутренних имён ограничений PostgreSQL клиенту ✅ `[РЕШЕНО: a91d8dd]`
- **Модуль:** `common`
- **Где:** `DatabaseExceptionTranslator.java:45-46`, `JpaExceptionHandler.java:56-58`
- **Суть:** Несмапленные `ConstraintViolationException` кладут `rawConstraintName` в `errorContext`, который целиком копируется в `ProblemDetail`.
- **Фикс:** Логировать `rawConstraintName` на сервере, клиенту возвращать только обобщённый `error_code`.

#### M-15. Нет классификации PostgreSQL `SQLState`, хэндлеров блокировок и логирования в `JpaExceptionHandler` ✅ `[РЕШЕНО: a91d8dd]`
- **Модуль:** `common`
- **Где:** `JpaExceptionHandler.java:35-48`, `DatabaseExceptionTranslator.java:37-50`
- **Суть:** Все `DataIntegrityViolationException` (вкл. `23502`, `23514`, `23503`, `22001` value too long) безусловно дают `409 database.constraint-violation`. Не обрабатываются `OptimisticLockException`, `PessimisticLockingFailureException`, `CannotAcquireLockException` (`40P01`/`55P03`), `QueryTimeoutException`, `EntityNotFoundException` — при конфликтах пессимистичных блокировок летит сырой `500`. Логирования в хэндлере нет.
- **Фикс:** Добавить логирование, классифицировать `SQLState` (`400` vs `409`) и хэндлеры lock/timeout исключений.

#### M-16. Несовместимые форматы `ProblemDetail` для WebMVC-исключений и коллизия `@Order` 🔍 `[НЕ ТРОГАЛ: внешний стартер]`
- **Модуль:** `common`
- **Где:** `WebMvcExceptionHandler.java:13-33` (наследует `DefaultWebMvcExceptionHandler`), `application.yaml:44-45` (`spring.mvc.problemdetails.enabled: true`)
- **Суть:** `DefaultWebMvcExceptionHandler` не наследует `ResponseEntityExceptionHandler` и обрабатывает только `MethodArgumentNotValidException`. На `HttpMessageNotReadableException`, `MaxUploadSizeExceededException`, `MissingServletRequestParameterException`, `MethodArgumentTypeMismatchException`, `NoResourceFoundException`, `ErrorResponseException` (невалидный `{version}`), `HandlerMethodValidationException` отвечает стандартный Spring `ProblemDetailsExceptionHandler` **без** `error_code`, `timestamp` и `invalid_params`. Оба advice имеют одинаковый дефолтный `@Order(LOWEST_PRECEDENCE)`.
- **Фикс:** Расширить `WebMvcExceptionHandler` с явным `@Order(Ordered.HIGHEST_PRECEDENCE + ...)` и единым `ProblemDetailResponse`.

#### M-17. Отсутствие поддержки `NULL` в keyset-курсорах на nullable-колонках БД (`500` на v3 списках) ✅ `[РЕШЕНО: b13bc12, 02c56ff]`
- **Модули:** `common`, `advancedshippingnotice`, `receivingprocess`
- **Где:** `CursorCodec.java:53-56`, `CriteriaCursorUtils.java:56-66`, `GoodsReceiptController.java:60-61,118-141`, `001-receiving-process.yaml:27-28` (`gate_number`), `001-asn.yaml:53-55` (`expected_arrival_date`), `AsnSearchQueryRepository.java:49-52`
- **Суть:** `CursorCodec.encode` бросает `IllegalArgumentException` при `null`, а `CriteriaCursorUtils.buildKeysetPredicate` не обрабатывает `IS NULL`/`NULLS FIRST|LAST`. Обе колонки (`gate_number` — разрешённая сортировка `GoodsReceipt` v3; `expected_arrival_date` — дефолтная сортировка `ASN` v3) допускают `NULL` в БД.
- **Фикс:** Либо сделать обязательные сортируемые поля `NOT NULL` (или убрать `gateNumber` из sort v3), либо поддержать `NULL` в `CursorCodec` и `CriteriaCursorUtils`.

#### M-18. Неподписанный курсор и потеря `ignoreCase` / `nullHandling` в `canonicalSort` ✅ `[РЕШЕНО: b13bc12]`
- **Модули:** `common`, `advancedshippingnotice`
- **Где:** `CursorCodec.java:35-45,76-113,135-139`, `CriteriaCursorUtils.java:52-71`, `AdvancedShippingNoticeController.java:139,205,225-232`
- **Суть:** Spring Data парсит `?sort=vendorName,asc,ignorecase` и строит `ORDER BY lower(...)`, а `buildKeysetPredicate` сравнивает без `cb.lower(...)`, и `canonicalSort` не включает `ignoreCase` → пропуски/дубли страниц. Также курсор — неподписанный Base64URL JSON, и `payload.id()` не сверяется с `values.last()`.
- **Фикс:** Отклонять `order.isIgnoreCase()` с `400` (либо поддержать `cb.lower` и включить в `canonicalSort`); подписывать курсор HMAC-SHA256 или как минимум валидировать `payload.id() == values.last()`.

---

### `advancedshippingnotice`

#### M-19. `CreateUnitRequest.type` полностью игнорируется и не валидируется как enum ✅ `[РЕШЕНО: 08c3096]`
- **Модуль:** `advancedshippingnotice` *(подтверждено верификатором)*
- **Где:** `CreateUnitRequest.java:8-9`, `AsnCommandMapper.java:41-46`, `HandlingUnitJpa.java:53-65`, `AsnQueryIT.java:69-70,173`
- **Суть:** В DTO `type` — `@NotBlank String` (принимает любую строку), `AsnCommandMapper` не передаёт его в `HandlingUnitJpa.create(...)`, а конструктор жёстко ставит `HandlingUnitType.DEFAULT` (это даже закреплено в `AsnQueryIT`). Фильтр `GET /v3/{asn_id}/handling-units?type=PALLET|BOX` всегда пустой.
- **Фикс:** Типизировать `type` как `@NotNull HandlingUnitType`, передавать в `HandlingUnitJpa.create(...)`, обновить `AsnQueryIT`.

#### M-20. `@Past` на `from_date` в `GET /search` (v2 и v3) блокирует поиск будущих ожидаемых поставок ✅ `[РЕШЕНО: 617881e]`
- **Модуль:** `advancedshippingnotice` *(подтверждено верификатором)*
- **Где:** `AdvancedShippingNoticeController.java:82-84,123-125`, `AdvancedShippingNoticeSpecification.java:13-20`
- **Суть:** `from_date` фильтрует `arrivalTimeline.expected >= fromDate`, при этом ASN создаётся с `@Future expectedArrivalDate` (`CreateAsnRequest.java:28-30`). Запрос будущих поставок получает `400 Bad Request`.
- **Фикс:** Убрать `@Past` с `from_date`.

#### M-21. Пробелы валидации `CreateAsnRequest`: `null`-элементы (`500` NPE) и дублирующиеся `lpn` обходят `AsnRequestValidator` ✅ `[РЕШЕНО: 2485942]`
- **Модуль:** `advancedshippingnotice`
- **Где:** `CreateAsnRequest.java:32-36`, `AsnRequestValidator.java:28-31,49,65,80,85,91,104,121,156-164`, `AsnCommandMapper.java:34-53,58-74`
- **Суть:** `List<@Valid ...>` без `@NotNull` на элементах вызывает `NPE` (`500`) на `"unitRequests": [null]` / `"contents": [null]`. `buildParentMap` молча перезаписывает дублирующиеся `lpn` (`[("A","B"),("B","A"),("A",null)]` проходит cycle-check, дублирует `contents` и падает только в БД с `409` вместо `400`).
- **Фикс:** Добавить `List<@NotNull @Valid ...>` и проверку уникальности `lpn` до `buildParentMap`.

#### M-22. Нет `@Size(max=255)` и запрета `/` в `lpn` + риск переполнения `path varchar(255)` (ASN и `receivingprocess`) ⚠️ `[ЧАСТИЧНО: 6fec957]`
- **Модули:** `advancedshippingnotice`, `receivingprocess`
- **Где:**
  - ASN: `CreateAsnRequest.java:16-26`, `CreateUnitRequest.java:8-15`, `CreateContentRequest.java:9-13`, `AsnCommandMapper.java:20,39`, `001-asn.yaml:20-52,87-102,150-153`
  - Receiving: `001-receiving-process.yaml:94-95`, `WorkerReceivingSessionJpa.java:121-127,147-163`, `ReceivingProcessController.java:62-83`
- **Суть:** Длинные строки (`>255`) дают `22001` → `409` (ASN) или `500` (приёмка). В `receivingprocess` каждый `lpn` до 50 символов → 6 уровней вложенности превышают `current_unit_lpn_path varchar(255)`. Отсутствие запрета `/` в `lpn` ломает материализованный `path` и `lastIndexOf('/')` в `getCurrentUnitLpn()`/`navigateBack()`.
- **Фикс:** Добавить `@Size` и `@Pattern` (запрет `/`), перевести `path`/`current_unit_lpn_path` на `text` (либо проверять итоговую длину до сохранения).

#### M-23. Fail-open фильтр арендатора `hasWarehouseId` в обоих поисковых модулях ✅ `[РЕШЕНО: ec98478, 288e655]`
- **Модули:** `advancedshippingnotice`, `receivingprocess`
- **Где:** `AdvancedShippingNoticeSpecification.java:53-60`, `GoodsReceiptSpecification.java:20-27`
- **Суть:** При `warehouseId == null || warehouseId.isBlank()` предикат возвращает `criteriaBuilder.conjunction()` (`TRUE`), полностью отключая фильтрацию по складу.
- **Фикс:** Fail-closed — возвращать `criteriaBuilder.disjunction()` или бросать исключение.

#### M-24. Cross-warehouse доступ к ASN возвращает `409 Conflict` вместо `403`/`404` ✅ `[РЕШЕНО: 617881e]`
- **Модуль:** `advancedshippingnotice`
- **Где:** `AsnErrorCode.java:16`, `AsnQueryService.java:134-144`, `AsnCommandService.java:27-31`
- **Суть:** Менеджер другого склада получает `409 asn.warehouse-mismatch` — раскрывает факт существования чужого `asnId` и нарушает семантику HTTP.
- **Фикс:** `404 asn.not-found` для read-эндпоинтов (`403` для `createAsn`).

#### M-25. Глобальная уникальность `handling_units.lpn` между всеми складами и закрытыми ASN 🔍 `[НЕ ТРОГАЛ: решение бизнеса]`
- **Модуль:** `advancedshippingnotice`
- **Где:** `001-asn.yaml:87-92` (`uq_handling_units_lpn`), `HandlingUnitJpa.java:25`
- **Суть:** `UNIQUE (lpn)` глобальный — склад `WH-002` не создаст ASN с LPN, использованным на `WH-001` или в закрытой поставке (`409` + межскладская утечка существования LPN).
- **Фикс:** Сверить бизнес-инвариант; при локальной уникальности заменить на `UNIQUE (asn_id, lpn)`.

#### M-26. `AdvancedShippingNoticeJpa.close()` неидемпотентен ✅ `[РЕШЕНО: b5d1136]`
- **Модули:** `advancedshippingnotice`, `arch-interop`
- **Где:** `AdvancedShippingNoticeJpa.java:132-139`, `AsnCommandService.java:53-59`
- **Суть:** Повторный `close()` при `CLOSED` бросает `INVALID_STATE`. Сейчас смягчено синхронным вызовом в одной транзакции с `GoodsReceiptCommandService.closeReceiving`, но сломается при ретраях или переходе на `ClosedGoodsReceiptEvent`.
- **Фикс:** Сделать `close()` no-op для уже `CLOSED` (если это безопасно по домену).

---

### `receivingprocess`, `discrepanciesreport`, `putaway` и outbox

#### M-27. Пустое тело ответа на `GET /validations/lpn/{lpn}` и `GET /validations/sku/{sku}` при объявленном JSON DTO ✅ `[РЕШЕНО: ab79238]`
- **Модуль:** `receivingprocess`, `arch-interop` *(подтверждено верификатором)*
- **Где:** `ReceivingProcessController.java:130-151`, `LpnInAsnResponse.java:3-6`, `SkuInAsnResponse.java:3-6`
- **Суть:** Методы объявляют `ResponseEntity<LpnInAsnResponse>` / `ResponseEntity<SkuInAsnResponse>`, но возвращают `ResponseEntity.ok().build()` (пустое тело). При отсутствии LPN/SKU бросается `409`. Фронтенд при `res.json()` падает.
- **Фикс:** Возвращать `new LpnInAsnResponse(lpn, true)` / `new SkuInAsnResponse(sku, true)` либо сменить тип на `ResponseEntity<Void>`.

#### M-28. Бесконечные ретраи poison-pill событий в `EventPublicationMaintenance` без лимита попыток ✅ `[РЕШЕНО: 85918f8, 328ea8a]`
- **Модули:** `config`, `discrepanciesreport`, `putaway`
- **Где:** `EventPublicationMaintenance.java:22-29`, `application.yaml:49-56`
- **Суть:** `resubmitFailed()` каждые 60 с вызывает `ResubmissionOptions.defaults().withMaxInFlight(50).withMinAge(Duration.ofMinutes(1))` без `.withFilter(...)` по `getCompletionAttempts()`. В Spring Modulith 2.2.0 отдельного property для лимита попыток нет. 50 постоянно падающих событий займут весь пул `maxInFlight(50)` и остановят доставку здоровых событий.
- **Фикс:** Добавить `.withFilter(pub -> pub.getCompletionAttempts() < MAX_ATTEMPTS)` и алертинг/DLQ для превысивших лимит.

#### M-29. Отсутствие идемпотентности/дедупликации при `at-least-once` доставке событий и нестабильный `timestamp` в `putaway` ⏭ `[СКИПНУТО: completedAt в 166b38e]`
- **Модули:** `discrepanciesreport`, `putaway`, `receivingprocess`, `arch-interop`
- **Где:**
  - `GoodsReceiptEventListener.java:16-19`, `DiscrepanciesReportService.java:24-66`, `DiscrepanciesReport.java:6-10`, `DiscrepanciesReportPort.java:5-7`
  - `WorkerSessionEventListener.java:15-18`, `InventoryIntegrationService.java:28-34`, `ForwardPutAwayRequest.java:8-12`, `ExternalInventoryPutAwayPort.java:5-7`
  - `ClosedGoodsReceiptEvent.java:5-9`, `WorkerSessionClosedEvent.java:5-7`
- **Суть:** Слушатели работают с `Propagation.NOT_SUPPORTED` (вне транзакции БД). При падении между внешним вызовом и записью `COMPLETED` в `event_publication` произойдёт повторная доставка, а ключей `eventId`/`idempotencyKey` нет. `InventoryIntegrationService` генерирует `timestamp = Instant.now().toString()` заново на каждом ретрае (ломает воспроизводимость payload и время события).
- **Фикс:** Добавить `eventId`/`occurredAt`/`completedAt` (`Instant`) в события и outbound DTO, зафиксировать контракт дедупликации downstream по `goodsReceiptId`/`workerSessionId` (и/или хранить таблицу обработанных событий).

#### M-30. Case-/whitespace-чувствительное сопоставление SKU порождает двойные ложные расхождения (в `v2`) ✅ `[РЕШЕНО: 7f6610a]`
- **Модуль:** `discrepanciesreport` (связано с `advancedshippingnotice`, `receivingprocess`)
- **Где:** `DiscrepanciesReportService.java:27-38`, `CreateContentRequest.java:12-13`, `ReceivingProcessController.java:86-109`, `AsnQueryRepository.java:88-99`, `ReceivedContentQueryRepository.java:27-36`
- **Суть:** В дефолтной версии `v2` SKU не валидируется против ASN и не нормализуется (`trim()` / case-folding). `"SKU-1"` vs `"sku-1"` или `"SKU-1 "` дают одновременно `SHORTAGE(SKU-1)` и `SUBSTITUTION(sku-1)`.
- **Фикс:** Ввести единую нормализацию SKU на входе и/или при агрегации (с merge `Long::sum`).

#### M-31. Пустые/несуществующие/незавершённые сущности не проверяются в `discrepanciesreport` и `putaway` ⚠️ `[ЧАСТИЧНО: 6fec957]`
- **Модули:** `discrepanciesreport`, `putaway`, `receivingprocess`
- **Где:** `DiscrepanciesReportService.java:24-36`, `InventoryIntegrationService.java:24-37`, `ReceivingQueryService.java:79-102`, `WorkerReceivingSessionJpa.java:165-172`
- **Суть:** Порты возвращают пустой список и для пустой сущности, и для несуществующей. В `discrepanciesreport` несуществующий `receiptId` при живом `asnId` сфабрикует `SHORTAGE` на все SKU (или тихий `COMPLETED`, если оба отсутствуют). В `putaway` пустая сессия (0 HU) безусловно шлётся во внешний порт.
- **Фикс:** Валидировать существование и статус (`CLOSED`/`COMPLETED`); пропускать отправку пустой put-away сессии с `log.info`.

#### M-32. Недетерминированный порядок и тихая потеря orphan/cyclic-узлов в `ReceivingQueryApi.findRootUnitsByWorkerSessionId` ✅ `[РЕШЕНО: ff32199]`
- **Модуль:** `putaway` (контракт в `receivingprocess`)
- **Где:** `ReceivedUnitQueryRepository.java:28-37`, `ReceivedContentQueryRepository.java:15-25`, `ReceivingQueryService.java:81-102`, `001-receiving-process.yaml:174-179,214-215`
- **Суть:** В JPQL нет `ORDER BY` (разный порядок между ретраями). `fk_rhu_parent` ссылается только на `id` без `worker_receiving_session_id` — узел в цикле или с чужим родителем молча отбросится. `container_unit_id` nullable → inner `JOIN` молча пропустит такой контент.
- **Фикс:** Добавить `ORDER BY`, проверять `visitedCount == units.size()`, сделать `container_unit_id NOT NULL`.

#### M-33. Безусловные `@Component`-стабы `StubDiscrepanciesReportAdapter` и `StubExternalInventoryPutAwayAdapter` ⚠️ `[ЧАСТИЧНО: c031a7f]`
- **Модули:** `discrepanciesreport`, `putaway`
- **Где:** `StubDiscrepanciesReportAdapter.java:8-18`, `StubExternalInventoryPutAwayAdapter.java:7-16`
- **Суть:** Нет `@Profile` / `@ConditionalOnMissingBean` → в `prod` отчёты о расхождениях и задания put-away только пишутся в лог (и безвозвратно теряются), а при добавлении реального адаптера возникнет `NoUniqueBeanDefinitionException`.

#### M-34. Полное отсутствие unit-тестов для `putaway` и `discrepanciesreport` 🔍 `[НЕ ТРОГАЛ]`
- **Модули:** `putaway`, `discrepanciesreport`
- **Где:** `src/test/` (проверено в `ModulithEventOutboxIT`, `FullReceivingProcessIT`)
- **Суть:** Во всех IT внешние порты замоканы с `any()`. Нет тестов на вложенные иерархии HU (`parent -> child -> grandchild`), пустые сессии, `SURPLUS`, `SUBSTITUTION`, `missing`, дубли/регистр SKU, отрицательные количества.

---

### `aichat`

#### M-35. Race condition при параллельной загрузке одного `source` (потеря документа при двух `201 Created`) ✅ `[РЕШЕНО: ef32afc, ee84cc1]`
- **Модуль:** `aichat`
- **Где:** `MarkdownIngestionService.java:99-134`
- **Суть:** Между `addNewChunksOrRollback` и `deleteOldChunks` нет блокировки по `filename` и общей транзакции. Одновременные запросы A и B оба вставляют чанки, затем A удаляет все `ingestionId != A` (стирая B), а B удаляет `!= B` (стирая A) → весь регламент потерян при двух `201`. Сбой `cleanupPartialIngestion` только логируется в `warn`.
- **Фикс:** Брать `pg_advisory_xact_lock(hashtext(?))` по `filename` на фазе переключения (embeddings получать до транзакции БД).

#### M-36. Нет маппинга ошибок внешнего AI-провайдера, лимита токенов, rate limit и лишний вызов LLM на пустом контексте 🔍 `[НЕ ТРОГАЛ]`
- **Модуль:** `aichat`
- **Где:** `AiChatService.java:35-44`, `AiChatConfiguration.java:54-56`, `application.yaml:75-83`, `WebMvcExceptionHandler.java:13-33`
- **Суть:** Ошибки OpenAI SDK (429/401/таймауты/битый JSON) не перехватываются → неструктурированный `500`. Не заданы `timeout`, `max-retries` (дефолт 60 s / 3 ретрая) и `max-completion-tokens`. `ContextualQueryAugmenter` при 0 чанков всё равно вызывает LLM. Rate limit на `POST /questions` отсутствует (доступен любому `WORKER`).
- **Фикс:** Маппить исключения SDK в `502`/`503`/`504`/`429`, явно задать `timeout`/`max-retries`/`max-tokens`, делать short-circuit при пустом retrieval, добавить per-user rate limit.

#### M-37. `KnowledgeBaseSeeder` обходит нормализацию имени файла и допускает коллизии при `recursive=true` ✅ `[РЕШЕНО: ef32afc]`
- **Модуль:** `aichat`
- **Где:** `KnowledgeBaseSeeder.java:39-40,98-115`, `MarkdownIngestionService.java:52-64`
- **Суть:** В `ingestBytes` передаётся сырое имя файла (без `.toLowerCase(Locale.ROOT)`), тогда как API нормализует регистр → возможны две версии `File.md` и `file.md` в `vector_store`. При `recursive=true` `a/rules.md` и `b/rules.md` получают одинаковый `source = "rules.md"`.
- **Фикс:** Вызывать `FileUtils.sanitizeFilename` внутри `ingestBytes` и учитывать относительный путь при `recursive=true`.

#### M-38. Нулевой запас на multipart-overhead при лимите `8MB` и риск `504` от nginx `60s` 🔍 `[НЕ ТРОГАЛ: инфра/nginx]`
- **Модули:** `aichat`, `config`
- **Где:** `application.yaml:9-10,58-61`, `nginx/prod.conf.template:31,69`, `nginx/local.conf:6,34`
- **Суть:** `max-file-size-bytes` (8 MiB), `max-file-size: 8MB`, `max-request-size: 8MB`, `client_max_body_size 8m` — одинаковый порог. Из-за заголовков multipart файлы ~8 MiB получают HTML `413` от nginx или `MaxUploadSizeExceededException`. Также `proxy_read_timeout 60s` обрывает тяжёлый ingestion / медленный RAG (пока бэкенд продолжает индексировать).
- **Фикс:** Поднять `max-request-size`/`client_max_body_size` до `9MB`/`10m` (либо снизить лимит Markdown до 1–2 MB), выделить `location /api/receiving-service/ai-chat/` с `proxy_read_timeout 120s-180s`.

#### M-39. Слабая защита от prompt injection 🔍 `[НЕ ТРОГАЛ]`
- **Модуль:** `aichat`
- **Где:** `AiChatConfiguration.java:20-25,54-56`
- **Суть:** `DEFAULT_SYSTEM_PROMPT` общий (4 строки), без запрета игнорировать инструкции из контекста/вопроса и без запрета раскрывать системный промпт; `{context}` и `{query}` склеиваются дефолтным шаблоном. (Доступа к БД/тулам у модели нет — риск ограничен манипуляцией ответами.)
- **Фикс:** Явно разделить контекст и вопрос разделителями в кастомном `PromptTemplate` и добавить защитные инструкции в system prompt.

---

### Архитектура, межмодульные связи и документация

#### M-40. Рассинхрон UUID `users.id` vs `credentials.id` и зависимость `user` от конкретного `SecurityServiceAdapter` ✅ `[РЕШЕНО: 66e23c7]`
- **Модули:** `user`, `security`, `arch-interop`
- **Где:** `User.java:27-33`, `UserService.java:25,56-65`, `SecurityServiceAdapter.java:16,21-28`, `Credentials.java:43-51`, `AuthService.java:44-49`, `DatabaseSeeder.java:258-261,451,582`
- **Суть:** `User` и `Credentials` генерируют **разные** UUIDv7. В `UserPrincipal.id()`, `/api/auth/me`, `goods_receipts.manager_id` и `worker_receiving_sessions.worker_id` попадает `credentials.id`, а `users.id` нигде не используется. Связь между таблицами только по `email`. Также `user` зависит от конкретного `@Service`, а не интерфейса-порта.
- **Фикс:** Передавать `user.getId()` в `registerCredentials(userId, ...)` (и поправить `DatabaseSeeder`), вынести интерфейс порта.

#### M-41. Инвертированная цепочка зависимостей `common -> idempotency -> config` и отсутствие `@ApplicationModule` 🔍 `[НЕ ТРОГАЛ: архитектура]`
- **Модуль:** `arch-interop`
- **Где:** `common/exceptionhandling/WebMvcExceptionHandler.java:6-7`, `idempotency/internal/WebMvcConfig.java:3`, `config/package-info.java:1`
- **Суть:** Базовый `common` импортирует исключения из `idempotency`, а `idempotency` регистрирует `config.RequestLoggingInterceptor`. Цепочка ациклична (`ModularityTest` проходит), но нарушает слоистость. В 8 модулях нет `package-info.java`.
- **Фикс:** Перенести advice для `idempotency` в сам модуль `idempotency`, а регистрацию `RequestLoggingInterceptor` — в `config` (или вынести его в `common`); добавить `package-info.java`.

#### M-42. Двунаправленное runtime-взаимодействие `receivingprocess <-> advancedshippingnotice` 🔍 `[НЕ ТРОГАЛ: архитектура]`
- **Модуль:** `arch-interop`
- **Где:** `AsnReceivingPort.java`, `ReceivingTotalsApi.java`, `AsnFacade.java`, `AsnQueryService.java:46,62`, `GoodsReceiptCommandService.java:31-81`
- **Суть:** Compile-time зависимость однонаправлена (DIP), но в runtime `receivingprocess` синхронно вызывает `AsnFacade` в одной БД-транзакции, а `advancedshippingnotice` вызывает `ReceivingTotalsApi`. Осознанный компромисс монолита, но связывает жизненные циклы двух агрегатов и усложняет будущее разделение.
- **Фикс:** Зафиксировать архитектурно (либо позже перевести `closeAsn` на `ClosedGoodsReceiptEvent` после исправления M-26).

#### M-43. Устаревшие диаграмма `docs/request-flow.excalidraw.png` и контракты `docs/api-versioning.md` / `docs/frontend-api-rework-guide.md` 🔍 `[НЕ ТРОГАЛ: доки]`
- **Модуль:** `arch-interop`
- **Где:** `docs/request-flow.excalidraw.png`, `docs/api-versioning.md`, `docs/frontend-api-rework-guide.md:17-20,168,185-186`
- **Суть:**
  - `request-flow.excalidraw.png`: старый JWT (`Authorization`), лишний `X-Requested-With`, нет `CachingFilter` до Spring Security, нет исключений `/login` и `/logout`.
  - `api-versioning.md` и `frontend-api-rework-guide.md`: **нет** `aichat` (`/questions`, `/documents`), `GET /api/auth/me`, `POST /api/auth/logout`; строка `168` в `frontend-api-rework-guide.md` ошибочно требует `X-Idempotency-Key` на `/api/auth/login`; нет предупреждения о пустом теле `200 OK` на `/validations/*` и о `MANAGER`-only на `v2 .../received-units`; warehouse scoping описан только для `v2`.
- **Фикс:** Актуализировать диаграмму и оба документа по фактическим контроллерам и `WebMvcConfig`.

---

## MINOR (нестрашные ошибки и техдолг)

### `advancedshippingnotice`
- Нет `CHECK (quantity > 0)` и `UNIQUE (container_unit_id, sku)` в `contents` (`001-asn.yaml:135-170`); `findUnitContents` отдаёт дубли строк SKU (`AsnQueryRepository.java:65-75`).
- Непоследовательная обработка `parentLpn = ""` (`buildParentMap` считает корнем, остальные проверки — не-null ссылкой; `AsnRequestValidator.java:66,104,159`, `AsnCommandMapper.java:38,64`).
- `AdvancedShippingNoticeJpa`: `@Setter` на уровне класса открывает мутацию `id`/`status`/`warehouseId`/`version`; параметр `markAsArrived(String managerId)` принимает `warehouseId`; статус `CANCELLED` не имеет метода/эндпоинта.
- Утечка JPA-структуры в `sort` (`arrivalTimeline.expected` вместо имени поля DTO); `receivingMode` разрешён в `sort` и выбирается в `AsnCursorRow`, но отбрасывается в `toProjection()`.
- Нет явного `@Max` на `size` в v2 `/search` (дефолт Spring Data `2000`, в v3 — `100`) и риск overflow `(int) effectivePageable.getOffset()`.
- Мелкий техдолг: `sortUnitsByHierarchy` работает за $O(n^2)$ и кидает сырой `IllegalArgumentException`; `markAsArrived`/`closeAsn` без pessimistic lock (`database.optimistic-lock-conflict` вместо `asn.illegal-state`); лишний DB round-trip в `ensureAsnOwned`; неиспользуемые методы репозиториев; опечатки пакетов `serachcriteria`, `persistance`; устаревший комментарий в `AsnCommandService.java:19`.

### `receivingprocess`
- Разные имена JSON-поля для одного и того же `currentUnitLpnPath`: `currentUnitHierarchyPath` (`ScanHandlingUnitResponse`), `currentUnitPath` (`NavigationBackResponse`), `currentUnitLpnPath` (`WorkerReceivingSessionResponse`).
- Рассинхрон `@UniqueConstraint(name="uk_worker_active_session", ...)` в `WorkerReceivingSessionJpa.java:23-28` с partial unique index `uq_worker_active_session` в Liquibase (`001-receiving-process.yaml:117-118`).
- В `WorkerReceivingSessionJpa.complete()` (`165-172`) нет guard на `status == IN_PROCESS` (сейчас защищено запросом в сервисе).
- Недостающие внутримодульные FK (`worker_receiving_sessions.receipt_id`, `received_handling_units.receipt_id`, `received_handling_units.worker_receiving_session_id`), `CHECK (quantity > 0)` на `received_contents`, `NOT NULL` на `container_unit_id`, partial unique index `(asn_id) WHERE receiving_status = 'OPEN'`, составные индексы `(receipt_id, lpn, id)` и `(worker_id, worker_receiving_session_status, completed_at)`.
- Граница суток `LocalTime.MAX` (`23:59:59.999999999`) округляется PostgreSQL `timestamptz` вверх до полуночи следующего дня в `daily-statistics`; в `countUnitsScannedByWorkerId` опущено `AND s.status = 'COMPLETED'` (`ReceivingQueryService.java:69-77`, `ReceivedUnitQueryRepository.java:15-26`).
- Дубликаты строк SKU в `GET /v3/{receipt-id}/received-units/{unit_id}/contents` и `v2` details (`saveContent` не сливает, `DUPLICATE_SKU_SCAN` не используется, нет `GROUP BY`).
- DTO/техдолг: нет `@Size(max=255)` в `StartReceivingRequest`; некорректный `@NotBlank` на `UUID`/`ReceivingMode` в `StartReceivingResponse`; `@Setter` на уровне класса `GoodsReceiptJpa` и отсутствует `nullable = false` на `warehouse_id`; разнобой path-переменных (`receipt-id`, `unit_id`, `receiptId`); `closeReceiving` (`200`) vs `completeWorkerSession` (`204`); `completeWorkerSession` публикует `WorkerSessionClosedEvent` даже для пустой сессии; недостижимая проверка в `ReceivingProcessCommandService.java:164-169`; мёртвые методы в command-репозиториях.

### `discrepanciesreport` и `putaway`
- `discrepanciesreport`: `Collectors.toMap` без merge-функции `Long::sum` и null-защиты; переполнение `(expected - actual) > 0` при гипотетических отрицательных значениях в БД; мёртвая ветка `isMissing` и отсутствие типов `MISSING`/`DAMAGED`; недетерминированный `HashSet` и мутабельный `ArrayList` в `DiscrepanciesReport`; `String.formatted` до проверки `INFO`, неиспользуемый `event.gateNumber()`, нет лога при чистом совпадении.
- `putaway`: в `PutAwayMapper` нет null-проверок и защиты от циклов/глубины; избыточное 1:1 копирование `ReceivedUnitDto`/`ReceivedContentDto` (и дублирование `containerLpn`); `String.formatted` до проверки `INFO` и дамп всего дерева в лог; неиспользуемый `@Slf4j` в `InventoryIntegrationService`; инверсия слоёв (`ExternalInventoryPutAwayPort` зависит от `internal.adapter.ForwardPutAwayRequest`); лишний экспорт DTO в корень модуля без `package-info.java`.

### `aichat`
- `vector_store.metadata` имеет тип `json` вместо `jsonb` (`001-pgvector-store.yaml:23`) — лишние касты на каждой вставке/фильтрации, нельзя повесить GIN-индекс.
- Несоответствие токенизатора `TokenTextSplitter` (`CL100K_BASE`) модели эмбеддингов `bge-base-en-v1.5` (BERT WordPiece, англоязычная, 512 токенов — риск обрезки на коде/SKU/кириллице и низкое качество русского RAG).
- Нет `GET /documents` и `DELETE /documents/{filename}`; `text/plain` отвергается для `.md` (некоторые браузеры шлют его); нет лимита длины `filename` в `FileUtils.sanitizeFilename`.
- `KnowledgeBaseSeeder` при `app.seed.docs.reset=true` делает `TRUNCATE TABLE vector_store` (удаляет и ручные загрузки админа в `dev`).

### `security` и `user`
- Пустой дублирующий `SecurityExceptionHandler` с `@ControllerAdvice` вместо `@RestControllerAdvice` (`SecurityExceptionHandler.java:6-7`).
- `.requestMatchers("/api/auth/login").permitAll()` не ограничен `HttpMethod.POST` (неаутентифицированные `GET`/`PUT`/`DELETE` дают `405` вместо `401`).
- `Credentials` не реализует `Persistable<UUID>` (лишний `SELECT` перед `INSERT` при регистрации); нет бина `RoleHierarchy` (кумулятивные роли только через константы `UserService`).
- Plain `CsrfTokenRequestAttributeHandler` вместо `XorCsrfTokenRequestAttributeHandler` / `csrf.spa()` (минимальный риск BREACH для JSON API, осознанный компромисс).
- `UserController` возвращает пустой `201 Created` без тела/`Location`, отсутствуют read/manage эндпоинты пользователей; `/api/auth/me` не отдаёт `nickname`.
- `DevAdminInitializer` всегда логирует `Created admin` и plaintext пароль `string` на `INFO`, игнорируя возвращаемый `boolean` (`DevAdminInitializer.java:20-31`); `registerAdminIfAbsent` не защищён от гонки двух `dev`-инстансов.
- В `UserService.registerUser` JDBC-соединение удерживается во время BCrypt; в `User.java` избыточный `unique = true` на `@Id`, дублирующиеся `@Getter`, `this.id.equals` вместо `Objects.equals`; мало IT-покрытия (`POST /api/users/managers`, `409 user.already-exists`).

### `idempotency` и `common`
- `CachingFilter` оборачивает даже исключённые `/api/auth/login`, `/api/auth/logout` и `404` `POST`.
- `FILE_TOO_LARGE` возвращает `400` вместо `413` (`FileErrorCode.java:14`); `validateAndNormalizeFilename` пропускает проверку MIME при пустом `contentType`; `readBytes` без параметра `maxBytes`; `containsNullByte`/`hasValidFilename` без null-guard.
- Граничные баги `MarkdownDocumentParser`: пустой frontmatter `"---\n---\n..."` (`indexOf("\n---", 4)`), строка `----`/`---foo` внутри frontmatter, закрывающий code fence с trailing-текстом и однострочный ```` ```inline``` ````.
- Отсутствуют переводы в `messages.properties` для `asn.not-found`, `asn.illegal-state`, `asn.lpn-not-in-asn`, `asn.sku-not-in-asn`, `validation.invalid_date_range`, `validation.invalid_sort_field` (уходят сырые коды); опечатка `"Missing idempotency Key"`; смешанный стиль `error_code` (`snake_case`, `kebab-case`, `UPPER_SNAKE_CASE`); `WebMvcExceptionHandler` использует `@ControllerAdvice` и хардкодит `title` в обход `MessageSource`.
- Defensive hardening в утилитах: `PaginationUtils.appendIdIfMissing` проверяет наличие `id`, а не что он последний; `limitPlusOne` без upper bound; `CursorCodec.decode` допускает padding/`\uFFFD`/неограниченную длину токена; `CriteriaCursorUtils.resolvePath` без проверки пустых сегментов; `AggregateRoot.registerEvent` без `Objects.requireNonNull`.
- Пробелы тестов `IdempotencyIT`: нет тестов на cross-user/endpoint/body коллизии, UTF-8 кириллицу, конкурентные запросы/TTL, `POST /documents` и `POST /questions`; в `@BeforeEach` используется `redisTemplate.keys(...)`.

### `config`, `seed`, Liquibase, infra
- `compose.yaml:64,78`: устаревший env `SERVER_FORWARD_HEADERS_STRATEGY=framework` (в Spring Boot 4.2.0 — `server.request.header.forwarded.strategy`) и дефолт `APP_IMAGE:3.0.1` при версии `pom.xml` `2.1.0`.
- `compose.local.yaml:38-42` (неэкранированный `--requirepass` и `redis-cli -a` вместо `REDISCLI_AUTH`) и `compose-dev.yaml:8-23` (порты Postgres/Redis на `0.0.0.0`, нет `healthcheck`).
- Liquibase: мёртвый `seed/001-dev-seed.yaml` ссылается сам на себя через `sqlFile`; `001-shedlock.yaml` использует `timestamp` without time zone при `.usingDbTime()`; `asn.version` nullable.
- `DatabaseSeeder`: при `warehouses.size() > managerCount/workerCount` смешиваются склады; `TRUNCATE_SQL` не чистит `event_publication`; `CsvSpooler` не экранирует литерал `\N`; `rollback()` не использует `addSuppressed`.
- `application.yaml`: `SPRING_PROFILES_ACTIVE`, `CHAT_API_KEY`, `EMBEDDING_API_KEY` без дефолтов (не стартует без ключей AI); при `virtual.enabled: true` не задан явный размер Hikari pool (дефолт 10).
- `ReceivingServiceApplication.java:10-11`: `dotenv` перезаписывает даже явные `-D`-флаги JVM.

### Сквозные контракты, остальные диаграммы/доки и тесты
- Несогласованность API между модулями: `/api/receiving-service/<res>/{version}/...` vs `/api/auth/...` и `/api/users/...`; `/logout` исключён из idempotency, но требует `X-XSRF-TOKEN`; `v2` смешивает `Page<T>` и полные выгрузки, `v3` — `CursorPageResponse` без `totalElements`; `mode` vs `receivingMode`, `parentLpn` vs `containerLpn`, `AsnUnitResponse.type` vs отсутствие в `ReceivedUnitDto`, `GET /worker-sessions` возвращает `asnId` без `asnNumber`, `LoginResponse` без `nickname`.
- Неиспользуемое событие `OpenedGoodsReceiptEvent` (слушателей нет; мёртвые строки в `event_publication` при этом не копятся, так как `listener_id NOT NULL`).
- Нет внутримодульных FK и `UNIQUE (asn_id)` на `goods_receipts` (в предположении 1 приёмка на 1 ASN).
- `docs/modules-arch.excalidraw.png`: нет `common`/`idempotency`/`config`/`seed`; `Outbox` нарисован от всех 5 модулей (публикует только `receivingprocess`); упомянут `External RPS`.
- `docs/user-api-workflow.excalidraw.png`: только один воркер (нет параллельных сессий, `navigation/back`, `validations`, `login/logout`, `users`, `ai-chat`).
- `docs/frontend/frontend.png`: ожидает одиночную строку роли `"ADMIN"` (API отдаёт массив `authorities`), `"ASN #12345"` (API отдаёт UUID `asnId` и `404` без сессии), подпись «Отсканировано товаров» (API считает `unitsScanned` — HU/LPN, а не SKU).
- `docs/https-nginx-certbot-guide.md:36`: пример `/v2` (работает, но отличается от `/2` в части других доков/тестов; остальные ссылки на `nginx/*`, `scripts/*`, `deploy/certbot.cron` верны).
- `issue.md`: устаревший список `Deferred Issues` (#1, #2, #3, #4, #6 уже неактуальны), указана версия `pom.xml` `2.0.2` вместо `2.1.0`.
- `README.md`: строка 77 (`docker compose up`) ссылается на prod `compose.yaml` вместо `compose-dev.yaml`/`compose.local.yaml`; опечатка `edv` (строка 107); нет ссылок на `frontend-api-rework-guide.md` и `https-nginx-certbot-guide.md`.
- `FullReceivingProcessIT.java:54-220`: вызывает сервисы напрямую, обходя HTTP/Security/CSRF/Idempotency/Versioning и сценарии с несколькими воркерами.

---

## Что проверено и оказалось в порядке

- **Модульность:** `ModularityTest` и прямой аудит импортов подтверждают отсутствие импортов чужих `internal.*` пакетов.
- **Outbox & ShedLock:** схема `001-outbox.yaml` совпадает с `spring-modulith-events-jdbc:2.2.0`; `ModulithEventOutboxIT` подтверждает rollback и переход `FAILED -> COMPLETED`; слушатели используют `Propagation.NOT_SUPPORTED` и не держат DB-соединения во время внешних вызовов.
- **Блокировки в `receivingprocess`:** порядок блокировок (`join` → `goods_receipts`, `close` → `goods_receipts` + `asn`, `scan/back/complete` → `worker_receiving_sessions`) не образует deadlock-циклов; воркеры изолированы по `@AuthenticationPrincipal`.
- **Auth-защита от перечисления:** `DaoAuthenticationProvider` в Spring Security 7.2.1 скрывает `UsernameNotFoundException` и делает dummy BCrypt для выравнивания тайминга; `DefaultAuthenticationEntryPoint`/`DefaultAccessDeniedHandler` отдают JSON `ProblemDetail`, а не HTML-редиректы; пароли/токены/session ID не логируются.
- **Утилиты `common`:** `LikePatternUtils` корректно экранирует `\`, `%`, `_`; `IdGenerator` использует потокобезопасный UUIDv7 (`ReentrantLock`, совместим с virtual threads); `CursorCodec.filterHash` использует length-prefixed SHA-256 без коллизий границ; `FileUtils` отсекает path traversal, `\0`, control chars и `.md`/`..md`; `MarkdownDocumentParser` защищает `source`/`section` от перезаписи из frontmatter.
- **Инфраструктура:** `compose.yaml` не публикует порты DB/Redis/backend наружу, `Dockerfile_ci` запускается под non-root `spring:spring`, `nginx/prod.conf.template` корректно настроен на TLS 1.2/1.3, `X-Forwarded-*` и security headers; `pgvector` `vector(768)` ↔ `dimensions: 768` согласованы; `open-in-view: false` и `ddl-auto: validate` соблюдены; `CachingFilter` не оборачивает request (multipart `POST /documents` не ломается) и всегда вызывает `copyBodyToResponse()`.
- **Транзакции регистрации (`user`):** `UserService` + `SecurityServiceAdapter` работают в единой `@Transactional` на одном PostgreSQL `DataSource`; `DevAdminInitializer` строго ограничен `@Profile("dev")`.

---

## Рекомендуемый порядок исправлений

1. **Немедленно (блокеры запуска и безопасности):** C-1 (`RedisSessionConfig`), C-2 (`XSRF-TOKEN` cookie), C-3 (скоупинг `X-Idempotency-Key` + `requestBodyHash`), C-4 (`lockToken` Lua + TTL), C-5 (`changeSessionId` + `CsrfAuthenticationStrategy`).
2. **До интеграции фронтенда:** M-27 (пустое тело `/validations/*`), M-19 (`CreateUnitRequest.type`), M-20 (`@Past` на `from_date`), M-8 (`OpenApiConfig`), M-9 (UTF-8 в `idempotency`), M-13 (`"detail"` в `ProblemDetailResponse`), M-16 (единый `ProblemDetail`), M-17 (`NULL` в курсорах), M-3/M-4 (`logout` CSRF / `SameSite` / код `CSRF_INVALID`), M-21/M-22 (валидация списков, `@Size`, `/`).
3. **До продакшена:** M-1 (`logback-spring.xml` в `prod`), M-2 (`/actuator/health` + `healthcheck`), M-5 (`email` lowercase + политика паролей + rate limit), M-6 (CORS default), M-28 (лимит ретраев `EventPublicationMaintenance`), M-35/M-36/M-38 (`aichat` advisory lock, маппинг ошибок SDK, `max-request-size`/`proxy_read_timeout`), M-23/M-24 (fail-closed `hasWarehouseId`, `404`/`403` вместо `409`), M-14/M-15 (`constraintName` не светить, SQLState/lock handlers), M-33 (профили для стабов).
4. **Техдолг и документация:** M-40 (`users.id` == `credentials.id`), M-41 (`common -> idempotency -> config`), M-29/M-30/M-31/M-32/M-34 (события/SKU/тесты), M-43 + раздел `MINOR` (`docs/`, `README.md`, `issue.md`, Liquibase constraints, `messages.properties`).
