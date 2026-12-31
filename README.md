# VibeWallet

Лицензионное модульное ядро электронных кошельков с двойной записью, KYC и расчётным центром.

## Стек

- **Язык и платформа:** Kotlin `2.4.21`, Java `25` (Temurin / OpenJDK 25), Gradle `9.1.0` (Kotlin DSL + Wrapper)
- **Backend:** Spring Boot `4.2.1` (Spring WebMVC, Spring Security, Spring Actuator, Bean Validation), Spring Modulith `2.2.0`
- **База данных и SQL:** PostgreSQL `18` (`postgres:18-alpine`), HikariCP, Flyway `12.11.0`, jOOQ `3.21.10` (runtime-версии управляются Spring Boot BOM `4.2.1`; версии для кодогенерации в `buildSrc` закреплены в `backend/gradle/libs.versions.toml` и синхронизированы с BOM)
- **Документация API:** OpenAPI `3.1` (`springdoc-openapi-starter-webmvc-ui` `3.3.1`)
- **Качество кода и тесты:** ktlint (`org.jlleitschuh.gradle.ktlint` `15.0.1`), JUnit 5, Testcontainers `2.0.5` (`postgres:18-alpine`)
- **Локальная инфраструктура:** Docker Compose (`postgres:18-alpine`, S3-совместимое объектное хранилище `pgsty/minio` и `pgsty/mc`, зафиксированные по `@sha256` digest)

## Структура репозитория

- `backend/` — Gradle-проект модульного монолита:
  - `backend/src/main/kotlin/com/vibewallet/VibeWalletApplication.kt` — точка входа приложения (`main`)
  - `backend/src/main/kotlin/com/vibewallet/` и `backend/src/main/java/com/vibewallet/` — модули Spring Modulith (`package-info.java` + интерфейсы модулей и пакеты `internal/`):
    - `identity` — учётные записи, credentials, сессии, справочник ролей (`security_role`) и разрешения интеграционных клиентов (`integration_action_permission`)
    - `owners` — профили владельцев и типы владельцев (`wallet_owner_type`)
    - `kyc` — заявки KYC, сессии съёмки и проверки
    - `wallets` — кошельки и справочник валют с `minor_unit_scale` (`wallet_currency`)
    - `ledger` — двойная запись, append-only журнал (`record_journal_transaction`) и балансы учётных счетов
    - `pricing` — комиссии и котировки
    - `operations` — денежные операции, резервы, идемпотентность, переходы состояний и очередь задач
    - `settlement` — поддерживаемая страна (`supported_country`), внешние банки, контрагенты, маршруты и пакетная отправка
    - `bankstub` (идентификатор модуля Spring Modulith: `bank_stub`) — изолированная банковская заглушка
    - `audit` — неизменяемый журнал аудита (`audit_event`), запись значимых действий и запрос с фильтрами и курсорной пагинацией
    - `api` — тонкий HTTP-слой (`/health`, OpenAPI 3.1 и маршруты `/api/v1`)
  - `backend/src/main/resources/application.yml` — конфигурация Spring Boot, HikariCP (`POSTGRES_APP_USER` по умолчанию `vibewallet_app`), Flyway (`POSTGRES_MIGRATOR_USER` по умолчанию `vibewallet_migrator`), jOOQ, Actuator и OpenAPI 3.1
  - `backend/src/main/resources/db/migration/V1__init_wallet_core.sql` — первая миграция Flyway (10 схем, таблицы, append-only триггеры на `ledger.*`, `audit.audit_event`, `operations.operation_state_transition`, процедуры `ledger.create_ledger_account` и `ledger.record_journal_transaction`, роли БД `vibewallet_app` и `vibewallet_readonly` с минимальными привилегиями, справочники: страна `RU`, 10 валют, тип владельца `INDIVIDUAL`, 6 ролей, системный принципал `SYSTEM`)
  - `backend/src/main/resources/db/migration/V2__preserve_ledger_balance_precision.sql` и `V3__add_integration_action_permissions_and_audit_indexes.sql` — миграции точности журнала, разрешений интеграционных клиентов и индексов аудита
  - `backend/src/test/kotlin/com/vibewallet/` — тесты Spring Modulith (`ModularityTests.kt`), unit-тесты (`HealthControllerTest.kt`, `LedgerValueTypesTest.kt`) и интеграционные тесты против PostgreSQL 18 в Testcontainers (`HealthAndOpenApiIntegrationTest.kt`, `IdentityAndAuditIntegrationTest.kt`, `FlywaySchemaAndLedgerIntegrationTest.kt`)
  - `backend/buildSrc/` — Gradle-задача `com.vibewallet.codegen.GenerateJooqFromFlywayTask` для кодогенерации jOOQ DSL из миграций Flyway на PostgreSQL 18
- `infra/postgres/start-postgres.sh` проверяет имена ролей при каждом запуске. `infra/postgres/01-create-roles.sh` создаёт ограниченный логин приложения и связывает его с групповой ролью `vibewallet_app` на чистой БД.
- `docker-compose.yml` и `.env.example` — локальное окружение PostgreSQL 18 и MinIO (S3)
- `docs/` и `GLOSSARY.md` — глоссарий предметной области, ADR (`docs/adr/0001-mvp-architecture.md`) и проектный DDL/API/Data дизайн

## Предварительные требования

- **JDK 25** (`JAVA_HOME` указывает на JDK 25)
- **Docker** и **Docker Compose** (для локальной инфраструктуры и Testcontainers / jOOQ codegen)

## Локальный запуск (из свежего checkout)

1. При необходимости скопируйте шаблон переменных окружения (имена переменных едины для `docker-compose.yml` и `backend/src/main/resources/application.yml`):

   ```bash
   cp .env.example .env
   ```

2. Поднимите PostgreSQL 18 и S3-совместимое хранилище MinIO (с автосозданием приватного бакета `vibewallet-kyc-local`):

   ```bash
   docker compose up -d
   ```

   - PostgreSQL 18: `localhost:5432` (БД `vibewallet`, мигратор `vibewallet_migrator`, роль приложения `vibewallet_app`)
   - MinIO S3 API: `http://localhost:9000` (консоль: `http://localhost:9001`, приватный бакет `vibewallet-kyc-local`)
   - PostgreSQL, S3 API и консоль публикуются на `127.0.0.1`. Имена мигратора и приложения задавайте раздельно. `vibewallet_readonly` зарезервирована для чтения.

3. Запустите backend из каталога `backend/` — по умолчанию Flyway выполняется под `vibewallet_migrator`, а runtime HikariCP подключается под ограниченной ролью `vibewallet_app`:

   ```bash
   cd backend
   ./gradlew bootRun
   ```

   Если вы изменили значения в `.env`, подгрузите их перед запуском (`set -a && source ../.env && set +a` на Linux/macOS или задайте соответствующие переменные окружения в PowerShell).

   На стенде применяйте миграции отдельным запуском с учётной записью мигратора. Для процесса приложения задайте `SPRING_FLYWAY_ENABLED=false`, ограниченный логин и пароль из конфигурации среды. HikariCP проверяет права пользователя при установлении соединения.

4. Проверка эндпоинтов:

   - Healthcheck: `GET http://localhost:8080/health` (`{"status":"UP","database":"UP"}`)
   - OpenAPI 3.1 JSON: `GET http://localhost:8080/v3/api-docs`
   - Swagger UI: `http://localhost:8080/swagger-ui.html`

5. Аутентификация, роли и аудит (префикс API — `/api/v1`):

   - `POST /api/v1/sessions` — вход с JSON `{"login":"...","password":"..."}`; возвращает `sessionToken`, `principalId`, `roles`, `expiresAt`. Передавайте токен в заголовке `Authorization: Bearer <sessionToken>`. В БД хранится только SHA-256 digest токена, TTL сессии задаётся `SESSION_TTL` (по умолчанию `8h`).
   - `DELETE /api/v1/sessions/current` — отзывает текущую сессию (`204`).
   - Роли: `OWNER`, `KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `INTEGRATION`, `DEMO_OPERATOR`. Неаутентифицированный запрос получает `401 AUTHENTICATION_REQUIRED`, недостаточные права — `403 ACCESS_DENIED`.
   - Интеграционный клиент с ролью `INTEGRATION` должен явно передать `walletOwnerId` и иметь разрешение на действие в `identity.integration_action_permission` (иначе `400 INVALID_REQUEST` / `403 ACCESS_DENIED`).
   - Единый контракт ошибок: `{"code":"...","message":"...","requestId":"..."}` и при необходимости `fieldErrors`; `requestId` также возвращается в заголовке `X-Request-Id`.
   - `GET /api/v1/admin/audit-events` (роль `ADMIN`) — журнал аудита с фильтрами `action`, `entityType`, `entityReference`, `actorId`, `occurredFrom`, `occurredTo`, курсором `cursor` и размером страницы `limit` (1–200, по умолчанию 50). Ответ: `{"items":[...],"nextCursor":"..."}`; чтение журнала также записывается в аудит.

## Сборка, кодогенерация, линтер и тесты

Все команды выполняются из каталога `backend/` (на Windows используйте `.\gradlew.bat` вместо `./gradlew`):

- **Генерация типобезопасного jOOQ DSL по миграциям Flyway (через PostgreSQL 18 Testcontainers):**

  ```bash
  ./gradlew generateJooq
  ```

- **Полная сборка и проверка (компиляция, `ktlintCheck`, границы Spring Modulith, unit- и Testcontainers-тесты):**

  ```bash
  ./gradlew check
  ```

- **Проверка стиля и автоформатирование ktlint:**

  ```bash
  ./gradlew ktlintCheck
  ./gradlew ktlintFormat
  ./gradlew -p buildSrc ktlintFormat
  ```

- **Запуск полного набора тестов:**

  ```bash
  ./gradlew test
  ```

- **Запуск одного тестового класса:**

  ```bash
  ./gradlew test --tests "com.vibewallet.ModularityTests"
  ./gradlew test --tests "com.vibewallet.api.HealthControllerTest"
  ./gradlew test --tests "com.vibewallet.api.HealthAndOpenApiIntegrationTest"
  ./gradlew test --tests "com.vibewallet.api.IdentityAndAuditIntegrationTest"
  ./gradlew test --tests "com.vibewallet.ledger.LedgerValueTypesTest"
  ./gradlew test --tests "com.vibewallet.ledger.FlywaySchemaAndLedgerIntegrationTest"
  ```

- **Сборка исполняемого JAR:**

  ```bash
  ./gradlew bootJar
  ```
