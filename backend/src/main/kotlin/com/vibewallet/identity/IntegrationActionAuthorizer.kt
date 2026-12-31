package com.vibewallet.identity

import java.util.UUID

interface IntegrationActionAuthorizer {
    fun authorize(
        principal: AuthenticatedPrincipal,
        action: String,
        walletOwnerId: UUID?,
        requestId: String?,
    )
}
