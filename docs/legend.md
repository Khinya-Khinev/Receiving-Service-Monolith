# Engineering War Stories (`receiving-service`)

Шпаргалка по 5 реальным инженерным проблемам из этого репозитория (Java 25, Spring Boot 4.2, Spring Security 7.2, Spring Modulith 2.2, PostgreSQL + `pgvector`, Redis). Все кейсы подтверждены тестами и коммитами в ветке `bug-fix`.

> **Формат для собеса:** Контекст → Симптом / Root cause → Почему тесты скрывали → Решение → Трейдоффы и вероятные вопросы.

---

## 1. Сессии в Redis и десериализация `SecurityContext` (`C-1` / `C-1b`)

- **Контекст:** Stateful-аутентификация через Spring Session + Redis (`APP_SESSION` cookie), Spring Boot 4.2.
- **Симптом и двойной баг:**
  1. **`C-1b`:** В `pom.xml` была подключена голая библиотека `org.springframework.session:spring-session-data-redis` вместо стартера `org.springframework.boot:spring-boot-starter-session-data-redis`. Без `AutoConfiguration.imports` Spring Boot **тихо откатывался на in-memory сессии Tomcat** (`StandardSessionFacade`) — `SessionRepositoryFilter` вообще не регистрировался, Redis простаивал.
  2. **`C-1`:** Как только Redis реально включился, после успешного `POST /api/auth/login` **каждый следующий запрос возвращал `401`**. Причина: `RedisSessionConfig` передавал в `GenericJacksonJsonRedisSerializer` дефолтный `JsonMapper` без полиморфной типизации и без `SecurityJacksonModules`. При чтении `RedisSerializer<Object>` не знал целевой класс и десериализовывал JSON в `LinkedHashMap` вместо `SecurityContextImpl` / `UsernamePasswordAuthenticationToken` / `UserPrincipal`. Затем `HttpSessionSecurityContextRepository` видел `!(obj instanceof SecurityContext)` и возвращал `null`.
- **Почему тесты это скрывали:** `AuthSessionFlowIT` использовал `MockMvcTester` + `MockHttpSession`, минуя реальный HTTP-стек Tomcat и сериализацию в Redis.
- **Решение (`7495056`):**
  - Замена зависимости на `org.springframework.boot:spring-boot-starter-session-data-redis`.
  - Отдельный `JsonMapper` в `RedisSessionConfig` (дефолтный `JsonMapper` приложения не трогается):
    - `SecurityJacksonModules.getModules(classLoader, typeValidatorBuilder)` — миксины Spring Security.
    - `UserPrincipalMixin` с `@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")` — потому что `UserPrincipal` это `record` (`final`), и `DefaultTyping.NON_FINAL` его не помечает.
    - `activateDefaultTyping(typeValidatorBuilder.build(), DefaultTyping.NON_FINAL)`.
    - Строгий allowlist в `BasicPolymorphicTypeValidator`: `UserPrincipal`, `java.util.ImmutableCollections`, `java.util.Collections$`.
  - Полностековый тест на реальном `RANDOM_PORT` + Testcontainers Redis (`AuditSecurityBugsIT`).
- **Вопросы, которые зададут:**
  - *Зачем MixIn?* Чтобы добавить `@JsonTypeInfo` к `UserPrincipal` снаружи, не таща Jackson-аннотации в публичный record модуля `security` (и для чужих классов из библиотек).
  - *Почему не `DefaultTyping.EVERYTHING`?* Дыра в безопасности (deserialization gadget attacks, если JSON в Redis подменят). `BasicPolymorphicTypeValidator` работает как allowlist.
  - *Зачем `ImmutableCollections` в allowlist?* `Set.copyOf(...)` создаёт `java.util.ImmutableCollections$Set12` / `SetN`, без разрешения в валидаторе десериализация падает.
  - *Почему в `MockMvc` кука называется `SESSION`, а в Tomcat `APP_SESSION`?* `server.servlet.session.cookie.name` биндится в `EmbeddedWebServerConfiguration`, который `MockMvc` не запускает.

---

## 2. Отложенный CSRF в Spring Security 7 и ротация на логине (`C-2` / `C-5` / `M-3` / `M-4`)

- **Контекст:** Stateless CSRF-защита для SPA через `CookieCsrfTokenRepository.withHttpOnlyFalse()` (схема **Double-Submit Cookie**: кука `XSRF-TOKEN` + заголовок `X-XSRF-TOKEN`).
- **Симптом:**
  - **1-й `POST` после логина падал с `403 MissingCsrfTokenException`, а 2-й проходил с `200`.**
  - Причина: в Spring Security 6/7 `CookieCsrfTokenRepository` создаёт **отложенный** (`SupplierCsrfToken`) токен. На `GET` и на исключённом `/api/auth/login` проверка не запускается, `getToken()` никто не вызывает → `Set-Cookie: XSRF-TOKEN` не отправляется. Первый же `POST` дёргает `get()`, видит отсутствие куки, **сам записывает `Set-Cookie: XSRF-TOKEN` в ответ `403`** и падает с `MissingCsrfTokenException`. На втором `POST` кука уже есть в браузере → проходит.
  - Плюс **`C-5`:** `AuthController.login()` писал `SecurityContext` вручную в обход `SessionAuthenticationStrategy` → при логине не ротировались ни `APP_SESSION` (session fixation), ни `XSRF-TOKEN`.
- **Как на самом деле работает `CookieCsrfTokenRepository`:**
  - В оперативке/Redis/БД сервиса **CSRF-токен вообще не хранится** — хранилищем выступает браузер.
  - На обычных `GET` `csrfToken.getToken()` видит существующую куку и ничего не меняет.
  - На `POST/PUT/DELETE` `CsrfFilter` сравнивает `cookie("XSRF-TOKEN")` и `header("X-XSRF-TOKEN")` через `MessageDigest.isEqual(...)` (constant-time). Параллельные запросы не конфликтуют.
  - Сайт `evil.com` не может прочитать куку чужого домена (Same-Origin Policy) и не может добавить кастомный заголовок `X-XSRF-TOKEN` без CORS.
- **Почему тесты скрывали:** `.with(csrf())` в `MockMvc`.
- **Решение (`7495056`, `baaa1a4`):**
  - `CsrfCookieFilter` (`OncePerRequestFilter`) после `CsrfFilter` вызывает `csrfToken.getToken()` → `XSRF-TOKEN` сразу выставляется на любом `GET`.
  - В `AuthController.login()`: `servletRequest.changeSessionId()` (если сессия уже была) + явный перевыпуск `csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(req), req, res)`.
  - `CookieCsrfTokenRepository.setCookieCustomizer(c -> c.sameSite("Lax"))` и отдельный `403` с `error_code: "CSRF_INVALID"` для `CsrfException` (`M-4`), чтобы фронт отличал протухший CSRF от нехватки прав.
  - На `/logout`: `csrfTokenRepository.saveToken(null, req, res)` и `sameSite("Lax")` на очищаемую `APP_SESSION` (`M-3`).
- **Вопросы, которые зададут:**
  - *Почему не `CsrfAuthenticationStrategy`?* Проверено по байткоду `spring-security-web-7`: если куки `XSRF-TOKEN` **до логина не было**, стратегия вообще ничего не делает (`if (loadToken(req) != null)`), а если была — удаляет и кладёт отложенный токен без `.get()`. Для REST/JSON логина явный вызов надёжнее и сохраняет автодокументацию в Swagger.
  - *Что если юзер перелогинился во вкладке B во время запроса во вкладке A?* Вкладка A получит `403 CSRF_INVALID`, перечитает свежую куку и повторит запрос.
  - *Что хранится в Redis при этом?* Только сессия (`APP_SESSION`), CSRF полностью stateless.

---

## 3. Идемпотентность `POST`: утечка кэша, отказ от обёртки тела, Lua-локи и сбой Redis (`C-3` / `C-4` / `M-9`..`M-12`)

- **Контекст:** Глобальный `IdempotencyInterceptor` + `CachingFilter` (`ContentCachingResponseWrapper`) для всех `POST` (кроме `/api/auth/login` и `/logout`) через заголовок `X-Idempotency-Key` и Redis.
- **Проблемы:**
  1. **`C-3` (критическая дыра безопасности):** Ключ хранился глобально как `idempotency:<key>` без пользователя, метода и URI. `preHandle` возвращал кэшированный `2xx` **до контроллера и до `@PreAuthorize`** → `WORKER` с тем же ключом мог получить кэшированный `201` от `MANAGER` (или чужого склада/эндпоинта).
  2. **`C-4` (гонка локов):** `tryLock` писал константу `"LOCKED"` с TTL `1m`, а `storeResponse` и `releaseLock` делали слепые `SET`/`DEL`. Если медленный запрос (например, LLM-вызов `ai-chat`) шёл > 60 с, ретрай брал новый лок, а завершившийся первый запрос **стирал или перезаписывал чужой лок**.
  3. **`M-9`..`M-12`:** Порча кириллицы (`ISO-8859-1` дефолт Tomcat), отсутствие валидации ключа (CRLF / длина / пробелы), необработанный сбой Redis в `afterCompletion` (превращал уже закоммиченный `2xx` в `500` и оставлял ключ залоченным), отсутствие `X-Idempotency-Replayed: true` и гонка `getResponse` (miss) → `acquireLock` (false).
- **Осознанное упрощение при ревью (`08a13a9`, `74f5df0`):**
  - Изначально для защиты от «тот же ключ с другим JSON-телом» была написана своя обёртка `CachedBodyHttpServletRequest` (потому что Spring'овский `ContentCachingRequestWrapper` буферизует тело лениво и в `preHandle` возвращает `byte[0]`).
  - На ревью решили, что свои стримы и `ReplayPrefixHttpServletRequest` — **переусложнение и лишняя точка отказа**. Полностью удалили обёртку тела (`+4 / -132` строки) и оставили только чистый хешированный скоуп ключа:
    ```text
    sha256(auth.getName()) + ":" + METHOD + ":" + sha256(uri + "\0" + rawKey)
    ```
  - *(Почему `auth.getName()`, а не `UserPrincipal`?* В проекте есть цепочка `common -> idempotency -> config`; импорт `security` создал бы цикл в `ModularityTest`.)*
- **Решение (`0d10af7`, `059f18b`, `74f5df0`, `10c1943`):**
  - Уникальный `lockToken = "LOCKED:" + UUID` + 2 атомарных Redis Lua-скрипта (compare-and-delete и compare-and-set с `PX`) + раздельные TTL (`2m` lock / `15m` cache).
  - UTF-8 по умолчанию при чтении/записи ответа (`getOutputStream`), лимит ключа `<= 128` (`[A-Za-z0-9._:-]+`), лимит кэшируемого тела `<= 1 MB`.
  - `try/catch` вокруг `storeResponse`/`releaseLock` в `afterCompletion` (сбой Redis после коммита `2xx` логируется, клиент получает свой `2xx`) + `503` на `RedisConnectionFailureException`.
  - `X-Idempotency-Replayed: true` и повторный `getResponse` при неудачном `acquireLock`.
- **Вопросы, которые зададут:**
  - *Почему не Redisson `RLock`?* Для одной лишь идемпотентности Redisson избыточен: он всё равно не умеет атомарно заменить lock-ключ на кэш ответа (нужны 2 ключа), плюс тянет второй Redis-клиент. Имеет смысл переезжать, когда понадобится ещё и rate limiter (`RRateLimiter`).
  - *Почему не `ContentCachingRequestWrapper`?* Он кэширует байты только в момент чтения контроллером; в `preHandle` он всегда пустой.
  - *Что если Redis упал после `COMMIT` транзакции БД?* Ошибка в `afterCompletion` перехватывается, делается best-effort `releaseLock`, и клиенту возвращается оригинальный успешный `2xx`.

---

## 4. Transactional Outbox и Dead Letter Queue без внешнего брокера (`M-28`)

- **Контекст:** Spring Modulith 2.2 JDBC event outbox (`event_publication`) + ShedLock `resubmitFailedEvents` (каждые 60 сек, `maxInFlight(50)`, `minAge(1m)`). Слушатели работают с `Propagation.NOT_SUPPORTED`, чтобы не держать DB-соединение во время внешних вызовов.
- **Проблема:**
  1. У `resubmitFailed()` не было лимита попыток (`completion_attempts`). 50 постоянно падающих poison-pill событий полностью занимали `maxInFlight(50)` и **навсегда блокировали доставку здоровых событий**.
  2. **Пойманная полумера (первый фикс `2eaef6b`):** `.withFilter(pub -> pub.getCompletionAttempts() < 5)` с `WARN`-логом. Минус: строки навсегда оставались в `event_publication` со `status = 'FAILED'` (`cleanCompleted()` их не чистит), очередь продолжала их сканировать каждые 60 сек и спамить `WARN`, и нигде не было явного состояния «событие умерло».
- **Решение (`10ed83e`):**
  - Новая таблица в Liquibase `event_publication_dlq (id UUID PK, event_type TEXT, listener_id TEXT, payload TEXT, moved_at TIMESTAMPTZ)`.
  - `id` совпадает с `event_publication.id` → естественная идемпотентность через `ON CONFLICT (id) DO NOTHING`.
  - `event_type`, `listener_id` (Spring Modulith хранит там класс+метод слушателя) и `serialized_event` копируются напрямую из outbox.
  - Один атомарный PostgreSQL CTE в `EventPublicationMaintenance.resubmitFailed()` до вызова `failed.resubmit(...)`:
    ```sql
    WITH moved AS (
        DELETE FROM event_publication
        WHERE status = 'FAILED'
          AND completion_attempts >= ?
        RETURNING id, event_type, listener_id, serialized_event
    )
    INSERT INTO event_publication_dlq (id, event_type, listener_id, payload, moved_at)
    SELECT id, event_type, listener_id, serialized_event, now()
    FROM moved
    ON CONFLICT (id) DO NOTHING
    ```
  - Проверено реальным PostgreSQL Testcontainers (`EventPublicationMaintenanceIT`).
- **Вопросы, которые зададут:**
  - *А где `last_error`?* Spring Modulith не сохраняет текст исключения в `event_publication` — если нужен, надо логировать/перехватывать в самих слушателях или обёртке.
  - *Почему атомарный CTE, а не `SELECT` → `INSERT` → `DELETE`?* В одном запросе Postgres гарантирует отсутствие гонки, потерь и дублей даже между несколькими репликами (плюс ShedLock).
  - *Зачем оставлять `.withFilter(...)`?* Тихая страховка на случай, если событие перейдёт порог попыток в середине текущего тика.
  - *Что с дедупликацией при at-least-once доставке (`M-29`)?* В реальном проде downstream обычно дедуплицирует по бизнес-ключу (`goodsReceiptId`/`workerSessionId`) либо через inbox-таблицу `processed_events (event_id PK)`.

---

## 5. Гонка при обновлении документов в `pgvector`: `ReentrantLock` → `pg_advisory_xact_lock` (`M-35` / `M-37`)

- **Контекст:** RAG-модуль `aichat` загружает Markdown-регламенты в PostgreSQL `pgvector` (`vector_store`). При повторной загрузке того же файла (`metadata->>'source'`) новые чанки вставляются с новым `ingestionId`, после чего старые удаляются (`source = filename AND ingestionId != current`).
- **Проблема (`M-35` — тихая потеря документа при двух `201 Created`):**
  1. Поток A вставляет `rules.md` с `ingestionId = A`.
  2. Поток B вставляет `rules.md` с `ingestionId = B`.
  3. Поток A выполняет `DELETE WHERE source = 'rules.md' AND ingestionId != 'A'` → **стирает B**.
  4. Поток B выполняет `DELETE WHERE source = 'rules.md' AND ingestionId != 'B'` → **стирает A**.
  5. Итог: оба запроса вернули **`201 Created`**, а документ **`rules.md` полностью удалён из базы**.
  - *(Плюс `M-37`: `KnowledgeBaseSeeder` передавал имя файла без `FileUtils.sanitizeFilename`, поэтому в БД могли сосуществовать `Rules.MD` и `rules.md`.)*
- **Почему первый фикс (`933ff04`, `ReentrantLock[64]`) был плохим:**
  - Java-лок защищает только **внутри одного инстанса JVM** — на 2+ репликах гонка возвращается.
  - Общий ресурс — не Java-память, а **строки в таблице PostgreSQL**.
  - Плюс лишний массив локов и ручной `cleanupPartialIngestion` на случай падения вставки.
- **Финальное решение (`a8cc2b8`):**
  - Заменили `ReentrantLock[64]`, `addNewChunksOrRollback` и `cleanupPartialIngestion` на `TransactionOperations` + **PostgreSQL advisory transaction lock**:
    ```java
    transactionOperations.executeWithoutResult(_ -> {
        acquireSourceLock(normalizedFilename); // SELECT pg_advisory_xact_lock(hashtext(?))
        addInBatches(chunks);
        deleteOldChunks(normalizedFilename, ingestionId);
    });
    ```
  - Лок **per-filename** (`rules.md` ждёт `rules.md`, а `doc-a.md` и `doc-b.md` грузятся параллельно).
  - Не блокирует `SELECT` (поиск в `ai-chat` продолжает работать).
  - Работает на любом числе реплик и **автоматически снимается** на `COMMIT` / `ROLLBACK`.
  - При любой ошибке вставки транзакция полностью откатывается самим Postgres — не нужен ручной `cleanupPartialIngestion`.
  - Проверено конкурентным тестом против реального PostgreSQL (`MarkdownIngestionIT`).
- **Вопросы, которые зададут:**
  - *Почему не `LOCK TABLE vector_store IN EXCLUSIVE MODE`?* Заблокировал бы загрузку разных файлов и мешал бы другим операциям с таблицей, тогда как `pg_advisory_xact_lock(hashtext(source))` сериализует только одинаковый `source`.
  - *Какой единственный минус?* `PgVectorStore.add()` ходит за эмбеддингами по HTTP внутри транзакции, удерживая соединение из Hikari-пула. Для редкой админской загрузки `.md` это нормально; при высокой нагрузке эмбеддинги считают **до** транзакции через `EmbeddingModel.embed(...)`.
  - *Бывают ли коллизии `hashtext()`?* `hashtext` возвращает 32-битный `int` — редкая коллизия просто заставит два разных файла подождать друг друга, корректность данных не нарушается.
