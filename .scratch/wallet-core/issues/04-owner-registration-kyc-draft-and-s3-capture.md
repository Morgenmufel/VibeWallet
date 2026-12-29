# 04: Регистрация WalletOwner, черновик KycApplication и сессии съёмки в S3

**What to build:** Публичная регистрация физлица (`POST /registrations` с созданием `WalletOwner` в `PENDING_KYC`, шифрованием номера паспорта и черновика `KycApplication`), чтение профиля и заявки (`GET /profile`, `GET /kyc/applications/{id}`), создание сессии съёмки (`POST /kyc/applications/{id}/capture-sessions`) и загрузка 4 типов артефактов (`PUT /kyc/applications/{id}/captures/{kind}`) в закрытое S3-хранилище.

**Blocked by:** 03: Управление OwnerType, банками и валютами

**Status:** ready-for-agent

- [ ] `POST /registrations` принимает реквизиты входа, анкету физлица и данные паспорта, шифрует `document_number_encrypted` и возвращает `201` с ID профиля и черновика `KycApplication`
- [ ] `GET /profile` и `GET /kyc/applications/{id}` возвращают профиль, статус KYC, список обязательных материалов и допустимые действия (без раскрытия подробных результатов сверки)
- [ ] `POST /kyc/applications/{id}/capture-sessions` создаёт сессию съёмки с уникальным `challenge` и сроком действия (`201`)
- [ ] `PUT /kyc/applications/{id}/captures/{kind}` принимает `DOCUMENT_FRONT`, `DOCUMENT_REGISTRATION`, `SELFIE_WITH_DOCUMENT` и `LIVENESS_EVIDENCE` только для действующей сессии своего черновика, сохраняет их в закрытое S3-хранилище и фиксирует `byte_count` и `content_digest` (поддерживаются `413 MEDIA_TOO_LARGE` и `415 UNSUPPORTED_MEDIA_TYPE`)
