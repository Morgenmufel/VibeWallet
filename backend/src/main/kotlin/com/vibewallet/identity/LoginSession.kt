package com.vibewallet.identity

import java.time.OffsetDateTime
import java.util.UUID

data class LoginSession(
    val token: String,
    val principalId: UUID,
    val roles: List<SecurityRoleCode>,
    val expiresAt: OffsetDateTime,
)
