package com.vibewallet.api

import java.time.OffsetDateTime
import java.util.UUID

data class AuditEventResponse(
    val id: UUID,
    val actorId: UUID,
    val action: String,
    val entityType: String,
    val entityReference: String,
    val requestId: String?,
    val reasonCode: String?,
    val changes: Map<String, Any?>,
    val occurredAt: OffsetDateTime,
)
