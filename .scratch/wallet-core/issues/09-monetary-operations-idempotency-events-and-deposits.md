# 09: MonetaryOperation, Idempotency-Key, события провайдера и BankDeposit

**What to build:** Ядро `monetary_operation`, журнала переходов `operation_state_transition`, транзакционного `operation_idempotency_key`, чтения операций и истории кошелька (`GET /operations/{id}`, `GET /wallets/{id}/history`), приёма входящих банковских пополнений (`POST /deposits`) и идемпотентного обработчика событий провайдера (`POST /internal/providers/{id}/events`).

**Blocked by:** 07: Wallet, append-only Ledger с system_shard и системные позиции, 08: Конфигурация Provider, Counterparty, версий Route и bank_stub

**Status:** ready-for-agent

- [ ] Денежные команды требуют `Idempotency-Key` (`400 IDEMPOTENCY_KEY_REQUIRED` при отсутствии); повтор с тем же ключом и параметрами (проверяется после аутентификации и до бизнес-валидации) возвращает `200`, исходный ID и актуальный статус, а конфликт параметров — `409 IDEMPOTENCY_CONFLICT`
- [ ] `POST /deposits` возвращает `202` и ставит `workflow_task(CREATE_DEPOSIT)` для получения реквизитов и уникального `deposit_reference`; операция видна в `GET /wallets/{id}/history` (с курсорной пагинацией) до подтверждения, без изменения остатка
- [ ] `POST /internal/providers/{id}/events` под учётной записью адаптера принимает внешнее событие (`202` новое / `200` повтор по `(payment_provider_id, external_event_id)`), а `PROCESS_PROVIDER_EVENT` при `SUCCEEDED` с совпадающей суммой и валютой однократно проводит `BANK_CLEARING → WALLET_AVAILABLE`
- [ ] `GET /operations/{id}` возвращает актуальное состояние, суммы и `deposit_reference` владельцу либо интеграционному клиенту с разрешением
- [ ] Все переходы состояний фиксируются в `operation_state_transition`
