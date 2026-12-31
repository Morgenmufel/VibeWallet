package com.vibewallet.audit.internal

import com.vibewallet.audit.AuditEventRecorder
import com.vibewallet.audit.RecordAuditEvent
import org.jooq.DSLContext
import org.jooq.JSONB
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import vibewallet.jooq.audit.tables.references.AUDIT_EVENT
import java.util.UUID

@Repository
internal class JooqAuditEventRecorder(
    private val dslContext: DSLContext,
    private val jsonMapper: JsonMapper,
) : AuditEventRecorder {
    @Transactional
    override fun record(event: RecordAuditEvent) {
        dslContext
            .insertInto(AUDIT_EVENT)
            .set(AUDIT_EVENT.ID, UUID.randomUUID())
            .set(AUDIT_EVENT.ACTOR_ID, event.actorId)
            .set(AUDIT_EVENT.ACTION, event.action)
            .set(AUDIT_EVENT.ENTITY_TYPE, event.entityType)
            .set(AUDIT_EVENT.ENTITY_REFERENCE, event.entityReference)
            .set(AUDIT_EVENT.REQUEST_ID, event.requestId)
            .set(AUDIT_EVENT.REASON_CODE, event.reasonCode)
            .set(AUDIT_EVENT.CHANGES, JSONB.valueOf(jsonMapper.writeValueAsString(event.changes)))
            .execute()
    }
}
