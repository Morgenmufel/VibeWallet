# 18: Каркас Frontend (React / TypeScript / Vite), OpenAPI-клиент и авторизация

**What to build:** Единый веб-проект на React + TypeScript + Vite (ESLint + Prettier), с типизированным HTTP-клиентом по OpenAPI 3.1, маршрутизацией кабинета владельца и админки по ролям, экранами входа/выхода (`POST /sessions`, `DELETE /sessions/current`), обработкой ошибок API и интеграцией в Docker Compose.

**Blocked by:** 02: Аутентификация, сессии, роли и журнал audit

**Status:** ready-for-agent

- [ ] Проект `frontend` на React + TypeScript + Vite собирается и проходит проверки ESLint и Prettier
- [ ] Генерируется или поддерживается типизированный клиент по контракту OpenAPI 3.1 с обработкой единого формата ошибок (`code`, `message`, `fieldErrors`)
- [ ] Работают вход/выход через сессии API и ролевая маршрутизация разделов кабинета (`OWNER`) и админки (`KYC_OPERATOR`, `PAYMENT_OPERATOR`, `ADMIN`, `DEMO_OPERATOR`)
- [ ] Веб-приложение подключено в локальный Docker Compose
