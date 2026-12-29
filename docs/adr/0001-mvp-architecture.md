# 0001. Архитектура и стек MVP VibeWallet

Статус — базовое решение для ТЗ.

## Развёртывание

Один экземпляр системы на лицензиата. Backend — модульный монолит на Kotlin/JVM, JDK 25, Spring Boot MVC, Spring Security, сборка Gradle Kotlin DSL с Wrapper. Версии зависимостей фиксируются при создании каркаса. Один артефакт backend можно запускать несколькими репликами с общей БД. Состояние сессий, операций, расписаний и задач сохраняется вне памяти процесса.

Хранилище — PostgreSQL 18, Flyway для миграций, jOOQ для явного SQL, HikariCP для пула. Фотографии и сигналы живого присутствия хранятся в закрытом S3-совместимом хранилище. Клиентский кабинет и админка — один React/TypeScript/Vite-проект с отдельными разделами; интеграции лицензиата используют версионированный REST API с OpenAPI 3.1. Локальный запуск — Docker Compose; стенд — контейнеры, HTTPS и отдельные базы и бакеты. Для браузерной съёмки требуется безопасный контекст, локально поддерживается localhost. [MDN getUserMedia](https://developer.mozilla.org/en-US/docs/Web/API/MediaDevices/getUserMedia)

Spring Actuator, Micrometer, Prometheus и Grafana дают метрики API, пула, процессов и воркеров. k6 генерирует измеримую нагрузку. Для асинхронных шагов MVP использует транзакционную очередь в PostgreSQL. [PostgreSQL SELECT и SKIP LOCKED](https://www.postgresql.org/docs/18/sql-select.html)

## Модули и зависимости

| Модуль | Владеет |
| --- | --- |
| `identity` | Вход, сессии, роли, интеграционные клиенты |
| `owners` | Профиль, типы владельцев, блокировка расходования |
| `kyc` | Заявки, материалы, проверки, решения и адаптеры проверок |
| `wallets` | Кошельки, номера, видимые остатки и история |
| `ledger` | Проводки, позиции, неделимые изменения денежных остатков |
| `pricing` | Процентные ставки, котировки и снимки стоимости |
| `operations` | Денежные команды, резерв, идемпотентность, машина состояний, очередь |
| `settlement` | Банки, контрагенты, маршруты, пакеты, адаптеры провайдеров |
| `audit` | Неизменяемый след действий сотрудников и интеграций |
| `api` | HTTP, проверки прав и преобразование DTO |

`api` вызывает интерфейсы модулей. `operations` координирует `owners`, `wallets`, `pricing`, `ledger` и `settlement`; `wallets` читает позиции через `ledger`; `kyc` обновляет статус через `owners`. `settlement` сохраняет результат внешней системы в свою очередь входящих событий. `operations` читает её через интерфейс модуля и применяет результат транзакционно. Циклы и обращение к внутренним пакетам проверяются Spring Modulith. Связи в БД обеспечивают целостность данных, доступ к изменению чужих таблиц идёт через владеющий модуль. [Spring Modulith Verification](https://docs.spring.io/spring-modulith/reference/verification.html)

## Правила реализации

- Backend группируется по модулям предметной области в `backend/src/main/kotlin`. Внутри модуля выделяются только нужные пакеты, например `settlement.routing`, `settlement.dispatch`, `settlement.provider`. Frontend группируется по пользовательским сценариям в `frontend/src/features`, например `registration`, `wallets`, `payouts`, `admin`. SQL-миграции — в `backend/src/main/resources/db/migration`. Состав каталогов описывается в README.
- Термины берутся из [словаря предметной области](../../GLOSSARY.md) и переносятся в SQL, Kotlin, DTO и API с сохранением смысла. Таблицы именуются существительными в единственном числе в `snake_case`. Kotlin использует 4 пробела, `PascalCase` для типов и DTO, `camelCase` для полей и методов. Методы называют действие, например `confirmBankPayout`, `reserveWalletFunds`, `applyPaymentProviderEvent`. Денежные поля отражают назначение и единицы измерения, например `reservedPrincipalAmountMinor` и `reservedFeeAmountMinor`.
- SOLID применяется через явное владение поведением, небольшие интерфейсы и направленные зависимости. Машина состояний определяет допустимые переходы. Адаптеры изолируют банки, реестр, проверку изображений и курсы. Контроллеры переводят HTTP в команды; правила проводок и переходов находятся в модулях. Инфраструктурные DTO и типы хранения остаются внутри соответствующих модулей.
- Проверять формат Kotlin через ktlint, TypeScript через ESLint и Prettier, границы модулей через Spring Modulith. Поддерживать читаемость по ревью. Каждый файл лежит в каталоге модуля или сценария, которому он нужен.

Типы развёртывания, частные библиотеки KYC, контракт готового источника курсов и параметры инфраструктуры уточняются в соответствующих тикетах. [Spring Boot Kotlin Support](https://docs.spring.io/spring-boot/reference/features/kotlin.html)

## Соответствие имён в SQL и Kotlin

| Предметный термин | Таблица | Модель Kotlin | Поле или DTO |
| --- | --- | --- | --- |
| Владелец кошелька | `wallet_owner` | `WalletOwner` | `walletOwnerId` |
| Заявка KYC | `kyc_application` | `KycApplication` | `kycApplicationId` |
| Денежная операция | `monetary_operation` | `MonetaryOperation` | `monetaryOperationId` |
| Резерв средств | `wallet_funds_reservation` | `WalletFundsReservation` | `reservedPrincipalAmountMinor` |
| Учётный счёт | `ledger_account` | `LedgerAccount` | `ledgerAccountId` |
| Проводка | `ledger_posting` | `LedgerPosting` | `postingAmountMinor` |
| Контрагент | `settlement_counterparty` | `SettlementCounterparty` | `settlementCounterpartyId` |
| Банковская выплата | `bank_payout` | `BankPayout` | `CreateBankPayoutRequest` |
| Пакет выплат | `payout_batch` | `PayoutBatch` | `payoutBatchId` |
