package com.vibewallet.audit

interface AuditEventRecorder {
    fun record(event: RecordAuditEvent)
}
