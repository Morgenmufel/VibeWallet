package com.vibewallet.audit

interface AuditEventQuery {
    fun query(filter: AuditEventFilter): AuditEventPage
}
