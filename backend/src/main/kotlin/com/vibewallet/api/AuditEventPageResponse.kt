package com.vibewallet.api

data class AuditEventPageResponse(
    val items: List<AuditEventResponse>,
    val nextCursor: String?,
)
