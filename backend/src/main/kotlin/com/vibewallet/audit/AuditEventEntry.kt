package com.vibewallet.audit

import java.time.OffsetDateTime
import java.util.UUID

/** Immutable audit trail record representing an operator, client, or system action. */
data class AuditEventEntry(
    val id: UUID,
    val actorId: UUID,
    val action: String,
    val entityType: String,
    val entityReference: String,
    val requestId: String?,
    val reasonCode: String?,
    val changes: String = "{}",
    val occurredAt: OffsetDateTime,
)
