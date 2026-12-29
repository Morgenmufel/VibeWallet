# 05: Отправка KycApplication, воркер workflow_task, проверки и учебный реестр

**What to build:** Отправка черновика `KycApplication` (`POST /kyc/applications/{id}/submit`), базовый воркер транзакционной очереди `workflow_task` (`FOR UPDATE SKIP LOCKED`, аренда `lease_until`/`lease_token`), адаптеры 8 обязательных проверок (выбор конкретных библиотек/алгоритмов остаётся за разработчиками за контрактами адаптеров) и изолированный учебный реестр (`simulated_registry_*`) с авто-одобрением (`ACTIVE`), авто-отказом (`REJECTED`) или передачей на разбор (`REVIEW`).

**Blocked by:** 04: Регистрация WalletOwner, черновик KycApplication и сессии съёмки в S3

**Status:** ready-for-agent

- [ ] `POST /kyc/applications/{id}/submit` замораживает снимок анкеты, проверяет комплектность материалов (неполный комплект → `422 CAPTURE_INCOMPLETE`), ставит `workflow_task(KYC_CHECK)` и возвращает `202`
- [ ] Воркер `workflow_task` выбирает задачи через `FOR UPDATE SKIP LOCKED` с ограниченной арендой (`lease_until`, `lease_token`) и защитой от снятия аренды устаревшим токеном
- [ ] Выполняются адаптеры 8 проверок (`FORM_MATCH`, `FACE_MATCH`, `SELFIE_DOCUMENT_MATCH`, `IMAGE_INTEGRITY`, `LIVENESS`, `REGISTRY_IDENTITY`, `REGISTRY_DOCUMENT`, `REGISTRY_WATCHLIST`) с записью `kyc_check_result`
- [ ] Успех всех проверок и чистое прохождение учебного реестра (`simulated_registry_*`) автоматически переводят `KycApplication` в `APPROVED` и `WalletOwner` в `ACTIVE` (с записью `kyc_decision`)
- [ ] Подтверждённое запрещающее совпадение в реестре или подлог ведут к `REJECTED`, спорный результат — к `REVIEW`, а недоступность обязательной сверки с реестром оставляет заявку в обработке с возможностью повтора
