package com.vibewallet.identity.internal

import com.vibewallet.audit.AuditEventRecorder
import com.vibewallet.audit.RecordAuditEvent
import com.vibewallet.identity.AuthenticatedPrincipal
import com.vibewallet.identity.InvalidCredentialsException
import com.vibewallet.identity.LoginSession
import com.vibewallet.identity.PrincipalKind
import com.vibewallet.identity.SecurityRoleCode
import com.vibewallet.identity.SessionService
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.identity.tables.references.LOGIN_CREDENTIAL
import vibewallet.jooq.identity.tables.references.LOGIN_SESSION
import vibewallet.jooq.identity.tables.references.PRINCIPAL_ROLE_GRANT
import vibewallet.jooq.identity.tables.references.SECURITY_PRINCIPAL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID

@Service
internal class JooqSessionService(
    private val dslContext: DSLContext,
    private val passwordEncoder: PasswordEncoder,
    private val auditEventRecorder: AuditEventRecorder,
    @Value("\${vibewallet.identity.session-ttl:8h}") private val sessionTtl: Duration,
) : SessionService {
    private val secureRandom = SecureRandom()

    @Transactional(noRollbackFor = [InvalidCredentialsException::class])
    override fun createSession(
        login: String,
        password: String,
        requestId: String?,
    ): LoginSession {
        val credential =
            dslContext
                .select(
                    SECURITY_PRINCIPAL.ID,
                    SECURITY_PRINCIPAL.ENABLED,
                    LOGIN_CREDENTIAL.SECRET_HASH,
                ).from(SECURITY_PRINCIPAL)
                .leftJoin(LOGIN_CREDENTIAL)
                .on(LOGIN_CREDENTIAL.PRINCIPAL_ID.eq(SECURITY_PRINCIPAL.ID))
                .where(SECURITY_PRINCIPAL.EXTERNAL_SUBJECT.eq(login))
                .fetchOne()
        val principalId = credential?.get(SECURITY_PRINCIPAL.ID)
        val enabled = credential?.get(SECURITY_PRINCIPAL.ENABLED) ?: false
        val secretHash = credential?.get(LOGIN_CREDENTIAL.SECRET_HASH)
        val passwordMatches =
            secretHash != null &&
                runCatching { passwordEncoder.matches(password, secretHash) }.getOrDefault(false)
        if (principalId == null || !enabled || !passwordMatches) {
            auditEventRecorder.record(
                RecordAuditEvent(
                    actorId = principalId ?: SYSTEM_PRINCIPAL_ID,
                    action = "session.login_failed",
                    entityType = "security_principal",
                    entityReference = login,
                    requestId = requestId,
                ),
            )
            throw InvalidCredentialsException()
        }

        val roles = loadRoles(principalId)
        val rawToken = generateToken()
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val expiresAt = now.plus(sessionTtl)
        dslContext
            .insertInto(LOGIN_SESSION)
            .set(LOGIN_SESSION.TOKEN_DIGEST, sha256(rawToken))
            .set(LOGIN_SESSION.PRINCIPAL_ID, principalId)
            .set(LOGIN_SESSION.CREATED_AT, now)
            .set(LOGIN_SESSION.EXPIRES_AT, expiresAt)
            .execute()
        auditEventRecorder.record(
            RecordAuditEvent(
                actorId = principalId,
                action = "session.created",
                entityType = "security_principal",
                entityReference = principalId.toString(),
                requestId = requestId,
            ),
        )
        return LoginSession(
            token = rawToken,
            principalId = principalId,
            roles = roles,
            expiresAt = expiresAt,
        )
    }

    @Transactional(readOnly = true)
    override fun authenticate(rawToken: String): AuthenticatedPrincipal? {
        if (rawToken.isBlank()) {
            return null
        }
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val record =
            dslContext
                .select(
                    SECURITY_PRINCIPAL.ID,
                    SECURITY_PRINCIPAL.EXTERNAL_SUBJECT,
                    SECURITY_PRINCIPAL.KIND,
                ).from(LOGIN_SESSION)
                .join(SECURITY_PRINCIPAL)
                .on(SECURITY_PRINCIPAL.ID.eq(LOGIN_SESSION.PRINCIPAL_ID))
                .where(LOGIN_SESSION.TOKEN_DIGEST.eq(sha256(rawToken)))
                .and(LOGIN_SESSION.REVOKED_AT.isNull)
                .and(LOGIN_SESSION.EXPIRES_AT.gt(now))
                .and(SECURITY_PRINCIPAL.ENABLED.isTrue)
                .fetchOne() ?: return null
        val principalId = requireNotNull(record.get(SECURITY_PRINCIPAL.ID))
        return AuthenticatedPrincipal(
            principalId = principalId,
            externalSubject = requireNotNull(record.get(SECURITY_PRINCIPAL.EXTERNAL_SUBJECT)),
            kind = PrincipalKind.valueOf(requireNotNull(record.get(SECURITY_PRINCIPAL.KIND))),
            roles = loadRoles(principalId).toSet(),
        )
    }

    @Transactional
    override fun revokeSession(
        rawToken: String,
        requestId: String?,
    ): Boolean {
        if (rawToken.isBlank()) {
            return false
        }
        val tokenDigest = sha256(rawToken)
        val principalId =
            dslContext
                .select(LOGIN_SESSION.PRINCIPAL_ID)
                .from(LOGIN_SESSION)
                .where(LOGIN_SESSION.TOKEN_DIGEST.eq(tokenDigest))
                .and(LOGIN_SESSION.REVOKED_AT.isNull)
                .fetchOne()
                ?.get(LOGIN_SESSION.PRINCIPAL_ID)
                ?: return false
        val updatedRows =
            dslContext
                .update(LOGIN_SESSION)
                .set(LOGIN_SESSION.REVOKED_AT, OffsetDateTime.now(ZoneOffset.UTC))
                .where(LOGIN_SESSION.TOKEN_DIGEST.eq(tokenDigest))
                .and(LOGIN_SESSION.REVOKED_AT.isNull)
                .execute()
        if (updatedRows > 0) {
            auditEventRecorder.record(
                RecordAuditEvent(
                    actorId = principalId,
                    action = "session.revoked",
                    entityType = "security_principal",
                    entityReference = principalId.toString(),
                    requestId = requestId,
                ),
            )
        }
        return updatedRows > 0
    }

    private fun loadRoles(principalId: UUID): List<SecurityRoleCode> =
        dslContext
            .select(PRINCIPAL_ROLE_GRANT.ROLE)
            .from(PRINCIPAL_ROLE_GRANT)
            .where(PRINCIPAL_ROLE_GRANT.PRINCIPAL_ID.eq(principalId))
            .orderBy(PRINCIPAL_ROLE_GRANT.ROLE.asc())
            .fetch { record -> SecurityRoleCode.valueOf(requireNotNull(record.get(PRINCIPAL_ROLE_GRANT.ROLE))) }

    private fun generateToken(): String {
        val tokenBytes = ByteArray(TOKEN_BYTE_LENGTH)
        secureRandom.nextBytes(tokenBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
    }

    private fun sha256(rawToken: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(StandardCharsets.UTF_8))

    companion object {
        private const val TOKEN_BYTE_LENGTH = 32
        private val SYSTEM_PRINCIPAL_ID: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
    }
}
