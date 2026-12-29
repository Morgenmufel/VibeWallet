# 15: Поллинг неопределённых выплат, operation_investigation и поздние события

**What to build:** Воркеры `BANK_POLL` и `INVESTIGATE_TIMEOUT` для выплат с неопределённым исходом (`AWAITING_PROVIDER`) в пределах `status_timeout_seconds`, открытие и ведение дел расследования (`operation_investigation`, `GET/PATCH /admin/investigations*`, `POST /admin/investigations/{id}/notes`) и обработка поздних `payment_provider_event`.

**Blocked by:** 14: Расписания, ручной запуск и пакетная отправка PayoutBatch

**Status:** ready-for-agent

- [ ] При неопределённом результате выплата остаётся в `AWAITING_PROVIDER` с активным резервом, а воркер `BANK_POLL` проверяет статус у прежнего провайдера до истечения `status_timeout_seconds`
- [ ] По истечении `status_timeout_seconds` воркер переводит выплату в `INVESTIGATION` с сохранением резерва и открывает `operation_investigation`
- [ ] Оператор видит дело со всей историей переходов и данными отправки, может назначить исполнителя, добавить заметку (`POST /admin/investigations/{id}/notes`) и закрыть дело (`PATCH /admin/investigations/{id}`), причём закрытие дела не переводит деньги и не меняет итог провайдера
- [ ] Поздний `payment_provider_event` по выплате в `INVESTIGATION` однократно применяет фактический денежный итог (`SUCCEEDED`/`FAILED`) и обновляет состояние операции
- [ ] Противоречащее позднему состоянию событие или несовпадение суммы/валюты открывает `operation_investigation` и сохраняет исходные проводки без перезаписи
