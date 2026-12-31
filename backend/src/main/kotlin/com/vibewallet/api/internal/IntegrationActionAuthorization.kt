package com.vibewallet.api.internal

import com.vibewallet.identity.AuthenticatedPrincipal
import com.vibewallet.identity.IntegrationActionAuthorizer
import com.vibewallet.identity.SecurityRoleCode
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class IntegrationActionAuthorization(
    private val integrationActionAuthorizer: IntegrationActionAuthorizer,
) {
    fun authorize(
        action: String,
        walletOwnerId: UUID?,
    ) {
        val authentication =
            SecurityContextHolder.getContext().authentication
                ?: throw AccessDeniedException("Authentication is required")
        val principal =
            authentication.principal as? AuthenticatedPrincipal
                ?: throw AccessDeniedException("Authentication is required")
        if (SecurityRoleCode.INTEGRATION !in principal.roles) {
            return
        }
        integrationActionAuthorizer.authorize(
            principal = principal,
            action = action,
            walletOwnerId = walletOwnerId,
            requestId = RequestIdFilter.currentRequestId(),
        )
    }
}
