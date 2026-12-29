# 13: Политика ручного одобрения выплат и операторские решения по операциям

**What to build:** Админская настройка порога ручного одобрения выплат (`GET/POST /admin/payout-review-policies`), направление выплат выше порога в `PENDING_APPROVAL` с сохранением резерва, админский просмотр владельцев и операций (`GET /admin/owners*`, `GET /admin/operations*`) и ручные решения оператора (`POST /admin/operations/{id}/decision`: `APPROVE`, `REJECT`, `CANCEL` до отправки).

**Blocked by:** 12: Банковские счета владельца (external_bank_account), котировки и BankPayout с Reservation

**Status:** ready-for-agent

- [ ] `ADMIN` управляет `bank_payout_review_policy` по валюте и `effective_at` (`threshold_minor`, пустой порог отключает ручное одобрение по сумме для этой валюты)
- [ ] Выплата, превышающая действующий порог, создаётся в `PENDING_APPROVAL` с активным `wallet_funds_reservation`; не превышающая — сразу в `READY` с выставленным `ready_at`
- [ ] `GET /admin/owners*` и `GET /admin/operations*` отдают профили, кошельки и операции с фильтрами и курсорами согласно роли оператора
- [ ] `PAYMENT_OPERATOR` через `POST /admin/operations/{id}/decision` (с причиной) может одобрить (`APPROVE` → `READY`) или отклонить/отменить до отправки (`REJECT`/`CANCEL` → освобождение `WALLET_RESERVED → WALLET_AVAILABLE`, статус резерва `RELEASED`), а попытка отменить уже отправленную операцию возвращает `409 INVALID_STATE`
