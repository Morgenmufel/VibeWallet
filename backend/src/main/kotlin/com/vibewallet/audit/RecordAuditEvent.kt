package com.vibewallet.audit

import java.util.UUID

data class RecordAuditEvent(
    val actorId: UUID,
    val action: String,
    val entityType: String,
    val entityReference: String,
    val requestId: String? = null,
    val reasonCode: String? = null,
    val changes: Map<String, Any?> = emptyMap(),
)
