# 03: Управление OwnerType, банками и валютами

**What to build:** Админские ручки управления справочниками типов владельцев (`GET/POST/PATCH /api/v1/admin/owner-types`) и внешних банков (`GET/POST/PATCH /api/v1/admin/banks`) с фиксацией изменений в `audit_event`, а также публичный просмотр поддерживаемых валют (`GET /api/v1/currencies`).

**Blocked by:** 02: Аутентификация, сессии, роли и журнал audit

**Status:** ready-for-agent

- [ ] `ADMIN` может создавать, просматривать и обновлять `wallet_owner_type` (`code`, `label`, `personal_registration_enabled`, `enabled`), причём дубликат конфигурации возвращает `409 DUPLICATE_CONFIGURATION`
- [ ] Добавление нового `OwnerType` без сценария регистрации не включает регистрацию юридических лиц
- [ ] `ADMIN` может создавать, просматривать и включать/отключать `external_bank` (`country_code`, `bank_code`, `name`, `enabled`)
- [ ] Изменения `OwnerType` и банков фиксируются в `audit.audit_event`
- [ ] `GET /api/v1/currencies` возвращает включённые валюты с их `minor_unit_scale`
