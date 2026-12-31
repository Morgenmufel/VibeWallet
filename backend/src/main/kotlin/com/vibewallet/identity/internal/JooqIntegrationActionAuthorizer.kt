package com.vibewallet.identity.internal

import com.vibewallet.audit.AuditEventRecorder
import com.vibewallet.audit.RecordAuditEvent
import com.vibewallet.identity.AuthenticatedPrincipal
import com.vibewallet.identity.IntegrationActionAuthorizer
import com.vibewallet.identity.IntegrationActionDeniedException
import com.vibewallet.identity.PrincipalKind
import com.vibewallet.identity.SecurityRoleCode
import com.vibewallet.identity.WalletOwnerIdRequiredException
import org.jooq.DSLContext
import org.springframework.stereotype.Service
import vibewallet.jooq.identity.tables.references.INTEGRATION_ACTION_PERMISSION
import java.util.UUID

@Service
internal class JooqIntegrationActionAuthorizer(
    private val dslContext: DSLContext,
    private val auditEventRecorder: AuditEventRecorder,
) : IntegrationActionAuthorizer {
    override fun authorize(
        principal: AuthenticatedPrincipal,
        action: String,
        walletOwnerId: UUID?,
        requestId: String?,
    ) {
        if (principal.kind != PrincipalKind.CLIENT || SecurityRoleCode.INTEGRATION !in principal.roles) {
            recordDenied(principal, action, walletOwnerId, requestId, "PERMISSION_MISSING")
            throw IntegrationActionDeniedException()
        }
        if (walletOwnerId == null) {
            recordDenied(principal, action, null, requestId, "WALLET_OWNER_ID_REQUIRED")
            throw WalletOwnerIdRequiredException()
        }
        val permitted =
            dslContext.fetchExists(
                dslContext
                    .selectOne()
                    .from(INTEGRATION_ACTION_PERMISSION)
                    .where(INTEGRATION_ACTION_PERMISSION.PRINCIPAL_ID.eq(principal.principalId))
                    .and(INTEGRATION_ACTION_PERMISSION.WALLET_OWNER_ID.eq(walletOwnerId))
                    .and(INTEGRATION_ACTION_PERMISSION.ACTION.eq(action)),
            )
        if (!permitted) {
            recordDenied(principal, action, walletOwnerId, requestId, "PERMISSION_MISSING")
            throw IntegrationActionDeniedException()
        }
        auditEventRecorder.record(
            RecordAuditEvent(
                actorId = principal.principalId,
                action = "integration.action_authorized",
                entityType = "wallet_owner",
                entityReference = walletOwnerId.toString(),
                requestId = requestId,
                changes = mapOf("action" to action),
            ),
        )
    }

    private fun recordDenied(
        principal: AuthenticatedPrincipal,
        action: String,
        walletOwnerId: UUID?,
        requestId: String?,
        reasonCode: String,
    ) {
        auditEventRecorder.record(
            RecordAuditEvent(
                actorId = principal.principalId,
                action = "integration.action_denied",
                entityType = "wallet_owner",
                entityReference = walletOwnerId?.toString() ?: "unknown",
                requestId = requestId,
                reasonCode = reasonCode,
                changes = mapOf("action" to action),
            ),
        )
    }
}
