# 01: Каркас backend, Docker Compose, Flyway-схема, jOOQ и Spring Modulith

**What to build:** Разворачиваемый из свежего checkout каркас модульного монолита на Kotlin + Gradle Kotlin DSL (JDK 25) + Spring Boot MVC + PostgreSQL 18 + HikariCP + jOOQ с первой миграцией Flyway по проектной DDL-схеме (10 схем, серверные процедуры записи журнала, разграничение ролей БД, начальные справочники), проверкой границ 10 модулей через Spring Modulith, OpenAPI 3.1, ktlint, `/health` и локальным Docker Compose (PostgreSQL 18 + S3-совместимое хранилище).

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Сборка Gradle Kotlin DSL под JDK 25 компилируется и проходит проверку стиля ktlint и границ модулей Spring Modulith для всех 10 модулей (`identity`, `owners`, `kyc`, `wallets`, `ledger`, `pricing`, `operations`, `settlement`, `bank_stub`, `audit`)
- [ ] Первая миграция Flyway разворачивает все 10 схем БД, серверные процедуры записи журнала, роли БД и стартовые справочники (страна, 10 валют с `minor_unit_scale`, базовый тип владельца, роли)
- [ ] jOOQ генерирует типобезопасный DSL по применённым миграциям Flyway
- [ ] Приложение поднимается против PostgreSQL 18 в Testcontainers, отдаёт `GET /health` и спецификацию OpenAPI 3.1
- [ ] Локальный Docker Compose поднимает PostgreSQL 18 и S3-совместимое объектное хранилище
