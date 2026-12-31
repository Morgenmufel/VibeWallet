package com.vibewallet.audit

data class AuditEventPage(
    val items: List<AuditEventEntry>,
    val nextCursor: String?,
)
