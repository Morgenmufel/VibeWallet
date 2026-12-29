# 16: Заморозка (wallet_owner_freeze), приостановка выплат (payout_suspension) и разморозка

**What to build:** Заморозка и разморозка владельца (`POST /admin/owners/{id}/freeze`, `POST /admin/owners/{id}/unfreeze`), блокирующая расходные операции и приостанавливающая ещё не разрешённые к отправке выплаты (`PAUSED`), с сохранением учёта входящих поступлений и явным операторским решением (`RESUME`/`CANCEL`) после разморозки.

**Blocked by:** 15: Поллинг неопределённых выплат, operation_investigation и поздние события

**Status:** ready-for-agent

- [ ] `POST /admin/owners/{id}/freeze` переводит `WalletOwner` в `FROZEN`, записывает `wallet_owner_freeze` (повтор несовместимого перехода → `409 INVALID_STATE`), блокирует новые расходные операции (`403 OWNER_FROZEN`) и делает доступный остаток равным `0` без фиктивных проводок
- [ ] Подтверждённые входящие `BankDeposit` и переводы зачисляются в общий остаток и видны в истории, оставаясь недоступными к расходованию до разморозки
- [ ] Выплаты в `PENDING_APPROVAL` и `READY` переводятся в `PAUSED` (с записью `payout_suspension` и выставлением `skipped_at` для неавторизованных `payout_batch_item`), а уже отправленные (`DISPATCHING`, `AWAITING_PROVIDER`, `INVESTIGATION`) продолжают получать статусы провайдера
- [ ] После `POST /admin/owners/{id}/unfreeze` выплаты в `PAUSED` не отправляются автоматически — по каждой из них оператор явно вызывает `RESUME` (возобновление в новом пакете) или `CANCEL` (освобождение резерва) через `POST /admin/operations/{id}/decision`
