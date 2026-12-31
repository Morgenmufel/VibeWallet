# Issue 02: Identity, Sessions, Roles and Audit — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver authentication/session lifecycle, six-role authorization, integration-client action authorization with explicit `walletOwnerId`, uniform API errors, and an immutable audit log query endpoint.

**Architecture:** Keep all persistence and jOOQ access inside owning modules (`identity`, `audit`); `api` only depends on module interfaces. Spring Security is configured statelessly with a bearer-token filter, a request-id filter, and JSON 401/403 handlers. Flyway V3 adds integration action permissions and audit query indexes.

**Tech Stack:** Kotlin 2.4.21, JDK 25, Spring Boot 4.2.1 (WebMVC, Security), Spring Modulith 2.2.0, jOOQ 3.21.10, PostgreSQL 18, Flyway 12.11.0, JUnit 5, Testcontainers.

**Spec:** `.scratch/wallet-core/issues/02-identity-sessions-roles-and-audit.md`, `docs/design/wallet-core-api.md`, `docs/design/wallet-core-data.md`, `docs/design/wallet-core-schema.sql`, `docs/adr/0001-mvp-architecture.md`.

## Global Constraints

- All JSON fields camelCase; base path `/api/v1`; timestamps ISO-8601 UTC offsets.
- All errors return `{code, message, requestId}` plus optional `fieldErrors`; never expose secrets, passwords, tokens or internal exception messages.
- Never log or audit passwords, session tokens or sensitive personal data.
- No `api` class may import generated `vibewallet.jooq..` classes; each module only accesses its own schema.
- Audit is append-only; never update/delete `audit.audit_event` (including in tests).
- Never push to `main`; integration only through PR to `dev`.
- TDD: write a failing test, verify failure, implement minimally, verify green, then refactor.

## Review Focus

- Bearer token with wrong casing, extra whitespace, missing token, revoked token, expired token, or disabled principal must always yield 401 `AUTHENTICATION_REQUIRED` (login itself yields 401 `INVALID_CREDENTIALS`).
- Audit pagination with equal timestamps must remain deterministic via `(occurred_at, id)` cursor ordering and not duplicate/skip rows.
- Malformed/unknown cursor, invalid limit, malformed UUID/datetime filters, and missing body/fields must yield structured 400 errors without a 500.
- Integration clients without `walletOwnerId` or with a permission for a different owner/action must be denied and audited.
- Audit reads by non-ADMIN roles must produce 403 `ACCESS_DENIED` and never leak audit data.

---

### Task 1: V3 migration and domain contracts

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__add_integration_action_permissions_and_audit_indexes.sql`
- Modify: `docs/design/wallet-core-schema.sql`
- Create: `backend/src/main/kotlin/com/vibewallet/identity/{PrincipalKind,AuthenticatedPrincipal,LoginSession,SessionService,IdentityExceptions,IntegrationActionAuthorizer}.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/audit/{RecordAuditEvent,AuditEventRecorder,AuditEventFilter,AuditEventPage,AuditEventQuery}.kt`

**Interfaces (Produced):**
- `PrincipalKind { HUMAN, CLIENT, SYSTEM }`
- `AuthenticatedPrincipal(principalId: UUID, externalSubject: String, kind: PrincipalKind, roles: Set<SecurityRoleCode>)`
- `LoginSession(token: String, principalId: UUID, roles: List<SecurityRoleCode>, expiresAt: OffsetDateTime)`
- `SessionService.createSession(login: String, password: String, requestId: String?): LoginSession`, `authenticate(rawToken: String): AuthenticatedPrincipal?`, `revokeSession(rawToken: String, requestId: String?): Boolean`
- `InvalidCredentialsException`, `WalletOwnerIdRequiredException`, `IntegrationActionDeniedException`
- `IntegrationActionAuthorizer.authorize(principal: AuthenticatedPrincipal, action: String, walletOwnerId: UUID?, requestId: String?)`
- `RecordAuditEvent(actorId: UUID, action: String, entityType: String, entityReference: String, requestId: String? = null, reasonCode: String? = null, changes: Map<String, Any?> = emptyMap())`
- `AuditEventRecorder.record(event: RecordAuditEvent)`
- `AuditEventFilter(action: String? = null, entityType: String? = null, entityReference: String? = null, actorId: UUID? = null, occurredFrom: OffsetDateTime? = null, occurredTo: OffsetDateTime? = null, cursor: String? = null, limit: Int = 50)`
- `AuditEventPage(items: List<AuditEventEntry>, nextCursor: String?)`
- `AuditEventQuery.query(filter: AuditEventFilter): AuditEventPage`, `InvalidAuditCursorException`

**Steps:**
- [ ] Write failing schema/contract tests (in Task 4 integration test or a small migration test) covering permission table grants/readonly access and contract compilation.
- [ ] Add V3 migration: `identity.integration_action_permission(principal_id uuid NOT NULL REFERENCES identity.security_principal, wallet_owner_id uuid NOT NULL, action text NOT NULL CHECK (length(action) > 0), granted_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (principal_id, wallet_owner_id, action))`; index `(wallet_owner_id, action, principal_id)`; grant `SELECT, INSERT, DELETE` to `vibewallet_app` and `SELECT` to `vibewallet_readonly`; audit indexes `(occurred_at DESC, id DESC)`, `(actor_id, occurred_at DESC)`, `(action, occurred_at DESC)`. Mirror DDL in `docs/design/wallet-core-schema.sql` and mention permissions in `docs/design/wallet-core-data.md`.
- [ ] Add public identity and audit contracts above; change identity module `allowedDependencies` to `{"audit"}`.
- [ ] Run `./gradlew.bat generateJooq` to generate jOOQ classes for the new table.

### Task 2: Audit module implementation

**Files:**
- Create: `backend/src/main/kotlin/com/vibewallet/audit/internal/JooqAuditEventRecorder.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/audit/internal/JooqAuditEventQuery.kt`

**Interfaces (Consumes):** Task 1 audit contracts, `JsonMapper`, `DSLContext`.

**Steps:**
- [ ] Write failing integration tests for: recorder inserts append-only row with JSONB changes and request/reason fields; query filters by action/entityType/entityReference/actorId/time range; deterministic cursor pagination with equal timestamps; invalid cursor raises `InvalidAuditCursorException`.
- [ ] Implement recorder using `audit.audit_event` insert (random UUID, DB default `occurred_at`, `JSONB.valueOf(jsonMapper.writeValueAsString(event.changes))`).
- [ ] Implement query with limit clamped/validated by API, `limit + 1` fetch, `(occurred_at, id) < (cursorOccurredAt, cursorId)` condition, cursor Base64URL of `instant|uuid` without padding, ordering `occurred_at DESC, id DESC`.
- [ ] Run focused tests green.

### Task 3: Identity module implementation

**Files:**
- Create: `backend/src/main/kotlin/com/vibewallet/identity/internal/JooqSessionService.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/identity/internal/JooqIntegrationActionAuthorizer.kt`
- Create configuration bean for `Clock` and session TTL if needed (`backend/src/main/kotlin/com/vibewallet/identity/internal/IdentityConfiguration.kt`)

**Interfaces (Consumes):** Task 1 identity contracts, Task 2 `AuditEventRecorder`, `PasswordEncoder`, `DSLContext`, `@Value("\${vibewallet.identity.session-ttl:8h}")` or `@ConfigurationProperties`.

**Steps:**
- [ ] Write failing integration tests for login success/failure/disabled principal/expired & revoked sessions/logout revocation, and integration action authorizer allow/deny cases including audit rows.
- [ ] Implement `JooqSessionService`: lookup principal by `external_subject` + credential, verify with `PasswordEncoder.matches`; on failure audit `session.login_failed` (actor principal id if found else SYSTEM `00000000-0000-0000-0000-000000000001`, entityType `security_principal`, entityReference login) and throw `InvalidCredentialsException`; on success generate 32 random bytes SecureRandom -> Base64URL no padding, store SHA-256 digest in `token_digest`, insert session with `expires_at = now + ttl`, audit `session.created`, return raw token once; `authenticate` joins principal and roles, checks enabled, `revoked_at IS NULL`, `expires_at > now`; `revokeSession` updates `revoked_at` when active and audits `session.revoked`.
- [ ] Implement `JooqIntegrationActionAuthorizer`: require `INTEGRATION` role/CLIENT kind; missing owner id -> audit `integration.action_denied` reason `WALLET_OWNER_ID_REQUIRED`, throw `WalletOwnerIdRequiredException`; missing permission row -> audit `integration.action_denied` reason `PERMISSION_MISSING`, throw `IntegrationActionDeniedException`; allowed -> audit `integration.action_authorized`; entityType `wallet_owner`, reference owner id or `unknown`, changes `{"action": action}`.
- [ ] Run focused tests green.

### Task 4: API security, errors, sessions, audit endpoint, integration guard

**Files:**
- Modify: `backend/gradle/libs.versions.toml`, `backend/build.gradle.kts`, `backend/src/main/resources/application.yml`, `backend/src/main/java/com/vibewallet/identity/package-info.java`, `backend/src/main/kotlin/com/vibewallet/api/internal/OpenApiConfiguration.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/api/{ApiErrorResponse,SessionController,CreateSessionRequest,SessionResponse,AuditEventController,AuditEventResponse,AuditEventPageResponse}.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/api/internal/{RequestIdFilter,ApiExceptionHandler,IntegrationActionAuthorization}.kt`
- Create: `backend/src/main/kotlin/com/vibewallet/api/internal/security/{SecurityConfiguration,BearerTokenAuthenticationFilter,ApiAuthenticationEntryPoint,ApiAccessDeniedHandler}.kt`
- Create tests: `backend/src/test/kotlin/com/vibewallet/api/SessionAndAuthorizationIntegrationTest.kt`, `backend/src/test/kotlin/com/vibewallet/api/AuditEndpointIntegrationTest.kt`, update `HealthAndOpenApiIntegrationTest.kt`, update `ModularityTests.kt` if needed.

**Interfaces (Consumes):** Task 1–3 contracts, Spring Security 7 `SecurityFilterChain`, `JsonMapper`.

**Steps:**
- [ ] Add `spring-boot-starter-security`; implement filters/config described in global design: permit `/health`, `/actuator/health/**`, `/actuator/info`, `/v3/api-docs/**`, `/swagger-ui.html`, `/swagger-ui/**`, `POST /api/v1/sessions`; require `ROLE_ADMIN` for `GET /api/v1/admin/audit-events`; stateless; disable csrf/basic/formLogin/logout; custom bearer filter; JSON 401/403 handlers; `DelegatingPasswordEncoder` bean.
- [ ] Implement `RequestIdFilter` (UUID, MDC `requestId`, `X-Request-Id` response header), `ApiErrorResponse` with omitted null `fieldErrors`, and `@RestControllerAdvice` mappings from design (400 `INVALID_REQUEST`, 401 `AUTHENTICATION_REQUIRED`/`INVALID_CREDENTIALS`, 403 `ACCESS_DENIED`, 404 `RESOURCE_NOT_FOUND`, 415 `UNSUPPORTED_MEDIA_TYPE`, 500 `INTERNAL_ERROR`).
- [ ] Implement `POST /api/v1/sessions` (validated `login`/`password`; 200 session token/principalId/roles/expiresAt), `DELETE /api/v1/sessions/current` (204, audit), `GET /api/v1/admin/audit-events` (ADMIN only; filters action/entityType/entityReference/actorId/occurredFrom/occurredTo/cursor/limit 1..200; maps `changes` JSON to object; records `audit_events.read` after query).
- [ ] Implement `IntegrationActionAuthorization.authorize(action, walletOwnerId, requestId)` reading `SecurityContextHolder` and delegating to `IntegrationActionAuthorizer` for `INTEGRATION` principals; test-only controller in integration test verifies 400 missing owner, 403 missing permission, 200 allowed, plus audit events.
- [ ] Extend OpenAPI with bearer scheme and paths; extend OpenAPI test assertions.
- [ ] Run all new tests and existing tests green; run ktlint and full `./gradlew.bat check`.

### Task 5: Documentation, ticket completion, commit/PR

**Files:**
- Modify: `README.md`, `.scratch/wallet-core/issues/02-identity-sessions-roles-and-audit.md`

**Steps:**
- [ ] Document session endpoints, bearer auth, six roles, integration owner-id permission rule, error contract, audit endpoint/filters/cursor, and session TTL config in README.
- [ ] Set ticket status `claimed` before/during implementation; after green checks add `## Answer`, mark acceptance checkboxes, set `Status: resolved`.
- [ ] Commit with clear message(s), verify `git status`/diff, push branch `feature/mt-02-identity-audit`, open PR into `dev` (never `main`) if remote/credentials allow.
