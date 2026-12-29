# 10: Тарифы operation_fee_rate, котировки и внутренние переводы (TRANSFER)

**What to build:** Админское управление версионируемыми ставками комиссии (`GET/POST /admin/fee-rates`), котировки и исполнение внутренних переводов (`POST /quotes/transfers`, `POST /transfers`) для своих и чужих `Wallet` в одной валюте с сохранением зафиксированной комиссии и защитой от гонок при конкурентных списаниях.

**Blocked by:** 09: MonetaryOperation, Idempotency-Key, события провайдера и BankDeposit

**Status:** ready-for-agent

- [ ] `ADMIN` просматривает и создаёт новые версии `operation_fee_rate` (`PAYOUT`, `CROSS_OWNER_TRANSFER`, `rate_bps`, `effective_at`); комиссия округляется вниз до минимальной единицы (логика округления покрыта unit-тестами)
- [ ] `POST /quotes/transfers` проверяет существование получателя (`404 RECIPIENT_NOT_FOUND`), запрещает перевод на тот же кошелёк (`422 SAME_WALLET`) и разные валюты (`422 CURRENCY_MISMATCH`), выставляет `fee = 0` для своих кошельков и рассчитанную комиссию для разных владельцев
- [ ] `POST /transfers` (`Idempotency-Key`) проверяет `QUOTE_EXPIRED` / `QUOTE_ALREADY_USED` (`409`), `INSUFFICIENT_FUNDS` (`422`) и атомарно переводит `principal` получателю и `fee` (если > 0) на `FEE_INCOME`
- [ ] Повтор принятого `POST /transfers` с тем же `Idempotency-Key` возвращает `200` и исходную операцию даже после истечения котировки или изменения тарифа
- [ ] Два конкурентных списания, превышающих остаток, гарантированно проводят не более одного без ухода в минус и без deadlock
