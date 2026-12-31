package com.vibewallet.audit

import java.time.OffsetDateTime
import java.util.UUID

data class AuditEventFilter(
    val action: String? = null,
    val entityType: String? = null,
    val entityReference: String? = null,
    val actorId: UUID? = null,
    val occurredFrom: OffsetDateTime? = null,
    val occurredTo: OffsetDateTime? = null,
    val cursor: String? = null,
    val limit: Int = DEFAULT_LIMIT,
) {
    companion object {
        const val DEFAULT_LIMIT = 50
        const val MAX_LIMIT = 200
    }
}
