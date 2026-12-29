# 02: Аутентификация, сессии, роли и журнал audit

**What to build:** Модули `identity` и `audit`: вход и выход через `POST /sessions` и `DELETE /sessions/current`, разграничение прав по 6 ролям (`OWNER`, `KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `INTEGRATION`, `DEMO_OPERATOR`), авторизация интеграционного клиента лицензиата с явным `walletOwnerId` и разрешением на операцию, единый формат ошибок API и просмотр журнала аудита `GET /api/v1/admin/audit-events`.

**Blocked by:** 01: Каркас backend, Docker Compose, Flyway-схема, jOOQ и Spring Modulith

**Status:** ready-for-agent

- [ ] `POST /sessions` создаёт сессию (`login_session`) с валидацией учётных данных (`login_credential`), а `DELETE /sessions/current` её отзывает (`204`)
- [ ] Доступ к маршрутам проверяется по 6 ролям (`OWNER`, `KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `INTEGRATION`, `DEMO_OPERATOR`); неаутентифицированные запросы получают `401`, недостаточные права — `403 ACCESS_DENIED`
- [ ] Интеграционный клиент (`INTEGRATION`) передаёт явный `walletOwnerId` и проверяется на разрешение действия
- [ ] Все ошибки возвращают единый контракт (`code`, `message`, `requestId` и при необходимости `fieldErrors`)
- [ ] Значимые действия и чтения записываются в `audit.audit_event`, а `GET /api/v1/admin/audit-events` возвращает их с фильтрами и курсорной пагинацией
