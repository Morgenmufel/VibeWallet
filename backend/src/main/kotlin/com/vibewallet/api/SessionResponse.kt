package com.vibewallet.api

import java.time.OffsetDateTime
import java.util.UUID

data class SessionResponse(
    val sessionToken: String,
    val principalId: UUID,
    val roles: List<String>,
    val expiresAt: OffsetDateTime,
)
