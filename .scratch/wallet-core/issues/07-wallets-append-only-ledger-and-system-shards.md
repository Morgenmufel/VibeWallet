# 07: Wallet, append-only Ledger с system_shard и системные позиции

**What to build:** Открытие и просмотр одновалютных `Wallet` (`POST /wallets`, `GET /wallets`, `GET /wallets/{id}`), парные учётные счета (`WALLET_AVAILABLE`, `WALLET_RESERVED`), шардированные системные счета (`FX_POSITION`, `FEE_INCOME`, `BANK_CLEARING` через `system_shard`), единый транзакционный интерфейс БД для append-only проводок с детерминированным порядком блокировок, просмотр системных позиций (`GET /admin/system-positions`) и unit-тесты целочисленной арифметики `*_minor`.

**Blocked by:** 05: Отправка KycApplication, воркер workflow_task, проверки и учебный реестр

**Status:** ready-for-agent

- [ ] `POST /wallets` открывает `Wallet` в поддерживаемой валюте с уникальным `wallet_number` (`201`) и парой счетов `WALLET_AVAILABLE`/`WALLET_RESERVED`; без статуса `ACTIVE` возвращается `403 KYC_REQUIRED`, при выключенной валюте — `422 UNSUPPORTED_CURRENCY`
- [ ] `GET /wallets` и `GET /wallets/{id}` возвращают `wallet_number`, валюту, общий (`WALLET_AVAILABLE + WALLET_RESERVED`), зарезервированный и доступный остатки
- [ ] Системные счета (`FX_POSITION`, `FEE_INCOME`, `BANK_CLEARING`) заведены по валютам и шардам (`system_shard`), а выбор шарда по ID операции стабилен при повторах
- [ ] Единый транзакционный интерфейс БД (`journal_transaction`, `ledger_posting`, `ledger_account_balance`) гарантирует баланс дебетов и кредитов по каждой валюте, неотрицательность пользовательских остатков, запрет `UPDATE`/`DELETE` журнала и детерминированный порядок блокировок (владельцы → операции → позиции)
- [ ] `GET /admin/system-positions` возвращает агрегированные по валютам остатки системных позиций; целочисленная арифметика `*_minor` покрыта unit-тестами
