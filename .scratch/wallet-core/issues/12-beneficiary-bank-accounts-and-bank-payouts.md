# 12: Банковские счета владельца (external_bank_account), котировки и BankPayout с Reservation

**What to build:** Управление внешними банковскими счетами получателя (`POST/GET/DELETE /bank-accounts` с шифрованием реквизитов и маской), котировка выплаты (`POST /quotes/payouts` с подбором активного маршрута по приоритету) и подтверждение выплаты (`POST /payouts`) с фиксацией версии маршрута, созданием `WalletFundsReservation` и переносом `principal + fee` в `WALLET_RESERVED`.

**Blocked by:** 10: Тарифы operation_fee_rate, котировки и внутренние переводы (TRANSFER)

**Status:** ready-for-agent

- [ ] `POST /bank-accounts` привязывает счёт активного `WalletOwner` в поддерживаемом банке и валюте (шифрует `account_reference_encrypted`, сохраняет маску `account_display_suffix`), при несовпадении возвращает `422 UNSUPPORTED_DESTINATION`; `GET` и `DELETE` (`204`) работают с проверкой принадлежности
- [ ] `POST /quotes/payouts` принимает `walletId`, платёжный идентификатор `external_bank_account` (свой или другого зарегистрированного владельца), сумму и проверяет наличие хотя бы одного активного `payout_route_version` по валюте и банку получателя (иначе `422 NO_SETTLEMENT_ROUTE`)
- [ ] `POST /payouts` (`202`, `Idempotency-Key`) повторно проверяет маршрут и средства, выбирает активный маршрут с наименьшим `priority` (при равенстве — наименьший ID), фиксирует `payout_route_id` и `revision` в `bank_payout`, создаёт `wallet_funds_reservation` (`ACTIVE`, `reservedPrincipalAmountMinor` + `reservedFeeAmountMinor`) и переводит сумму с комиссией в `WALLET_RESERVED`
- [ ] Зафиксированная комиссия и версия маршрута сохраняются при последующем изменении тарифа или отключении маршрута
