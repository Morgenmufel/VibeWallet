# 08: Конфигурация Provider, Counterparty, версий Route и bank_stub

**What to build:** Админские ручки настройки `payment_provider` (`/admin/providers`), `settlement_counterparty` (`/admin/counterparties`), `payout_route` и версий `payout_route_version` (`/admin/routes`, `/admin/routes/{id}/versions`) с расписаниями, часовыми поясами и размерами пакетов, а также изолированная банковская заглушка `bank_stub` и демо-ручка управления исходами `POST /demo/providers/{id}/requests/{requestReference}/outcomes`.

**Blocked by:** 03: Управление OwnerType, банками и валютами

**Status:** ready-for-agent

- [ ] `ADMIN` управляет провайдерами (`GET/POST/PATCH /admin/providers`, без раскрытия секретов в ответах) и контрагентами (`GET/POST/PATCH /admin/counterparties` с масками счетов и проверкой валюты)
- [ ] `ADMIN` управляет маршрутами и создаёт новые версии (`GET/POST/PATCH /admin/routes`, `POST /admin/routes/{id}/versions`) с типом (`SAME_BANK`/`DOMESTIC_INTERBANK`), приоритетом, допустимыми банками, cron + IANA timezone, `max_batch_size` и `status_timeout_seconds`; несовместимые валюта или банк возвращают `422 CURRENCY_MISMATCH`/`UNSUPPORTED_DESTINATION`
- [ ] Отключение конфигурации запрещает её выбор новыми операциями, сохраняя историю и доработку уже подтверждённых операций
- [ ] `bank_stub` хранит тестовые остатки (`simulated_bank_account_balance`) и заявки (`simulated_bank_transfer_request` с дедупликацией) отдельно от `ledger`, а `DEMO_OPERATOR` может задавать исходы через `POST /demo/providers/{id}/requests/{requestReference}/outcomes`
