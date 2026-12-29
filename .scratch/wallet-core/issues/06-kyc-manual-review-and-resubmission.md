# 06: Очередь ручного разбора KYC для оператора и повторная подача

**What to build:** Интерфейс `KYC_OPERATOR` для просмотра очереди спорных заявок и принятия решений (`GET /admin/kyc/cases`, `GET /admin/kyc/cases/{id}`, `POST /admin/kyc/cases/{id}/decision` с аудитом доступа к материалам), а также повторная подача новой `KycApplication` заявителем после отказа (`POST /kyc/applications`).

**Blocked by:** 05: Отправка KycApplication, воркер workflow_task, проверки и учебный реестр

**Status:** ready-for-agent

- [ ] `KYC_OPERATOR` видит очередь заявок в `REVIEW` (`GET /admin/kyc/cases`) и карточку заявки с материалами и результатами проверок (`GET /admin/kyc/cases/{id}`), причём доступ к материалам фиксируется в `audit.audit_event`
- [ ] `POST /admin/kyc/cases/{id}/decision` требует причину решения; попытка одобрить без завершённой сверки с реестром возвращает `409 REGISTRY_CHECK_REQUIRED`, а при запрещающем совпадении в перечне — `409 INVALID_STATE`
- [ ] После `REJECTED` владелец может подать новую заявку через `POST /kyc/applications` (`201`, новый черновик с сохранением истории прежних попыток), а при наличии незакрытой заявки получает `409 INVALID_STATE`
