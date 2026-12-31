# 02: Аутентификация, сессии, роли и журнал audit

**What to build:** Модули `identity` и `audit`: вход и выход через `POST /sessions` и `DELETE /sessions/current`, разграничение прав по 6 ролям (`OWNER`, `KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `INTEGRATION`, `DEMO_OPERATOR`), авторизация интеграционного клиента лицензиата с явным `walletOwnerId` и разрешением на операцию, единый формат ошибок API и просмотр журнала аудита `GET /api/v1/admin/audit-events`.

**Blocked by:** 01: Каркас backend, Docker Compose, Flyway-схема, jOOQ и Spring Modulith

**Status:** resolved

- [x] `POST /sessions` создаёт сессию (`login_session`) с валидацией учётных данных (`login_credential`), а `DELETE /sessions/current` её отзывает (`204`)
- [x] Доступ к маршрутам проверяется по 6 ролям (`OWNER`, `KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `INTEGRATION`, `DEMO_OPERATOR`); неаутентифицированные запросы получают `401`, недостаточные права — `403 ACCESS_DENIED`
- [x] Интеграционный клиент (`INTEGRATION`) передаёт явный `walletOwnerId` и проверяется на разрешение действия
- [x] Все ошибки возвращают единый контракт (`code`, `message`, `requestId` и при необходимости `fieldErrors`)
- [x] Значимые действия и чтения записываются в `audit.audit_event`, а `GET /api/v1/admin/audit-events` возвращает их с фильтрами и курсорной пагинацией

## Answer

Реализованы модули `identity` и `audit`, а также HTTP-слой и защита Spring Security:

- Сессии: `POST /api/v1/sessions` проверяет `login_credential` через делегирующий `PasswordEncoder`, создаёт запись в `login_session` с SHA-256 digest случайного 32-байтного токена и TTL (по умолчанию `8h`), возвращает токен, `principalId`, роли и `expiresAt`. `DELETE /api/v1/sessions/current` отзывает текущую сессию с ответом `204`. Неактивные, отозванные, просроченные сессии и отключённые принципалы отклоняются.
- Роли: настроена stateless-авторизация Spring Security с bearer-фильтром и проверкой ролей из `principal_role_grant`; неаутентифицированные запросы получают `401 AUTHENTICATION_REQUIRED`, недостаточные права — `403 ACCESS_DENIED`. `GET /api/v1/admin/audit-events` доступен только роли `ADMIN`.
- Интеграционные клиенты: добавлена миграция `V3__add_integration_action_permissions_and_audit_indexes.sql` с таблицей `identity.integration_action_permission` и индексами аудита. `IntegrationActionAuthorizer` требует явный `walletOwnerId` и разрешение `(principal_id, wallet_owner_id, action)`, отклоняя отсутствие владельца (`400 INVALID_REQUEST`) и отсутствие права (`403 ACCESS_DENIED`); решения пишутся в аудит.
- Ошибки API: единый `ApiErrorResponse` (`code`, `message`, `requestId`, опционально `fieldErrors`), заголовок `X-Request-Id`, обработка валидации, некорректных данных, 401/403/404/415/500 и security-обработчики.
- Аудит: append-only запись событий входа, неудачного входа, выхода, чтения журнала и интеграционных проверок; `GET /api/v1/admin/audit-events` поддерживает фильтры `action`, `entityType`, `entityReference`, `actorId`, `occurredFrom`, `occurredTo`, курсорную пагинацию `(occurred_at, id)` и `limit` 1–200. Ответ содержит `items` и `nextCursor`, `changes` возвращается JSON-объектом.
- Обновлены README, проектный DDL, описание данных и OpenAPI-схема (bearer scheme).

Проверка: `backend/gradlew.bat check` — успешно (ktlint, Spring Modulith/ArchUnit, unit- и Testcontainers-интеграционные тесты, включая `IdentityAndAuditIntegrationTest`).
