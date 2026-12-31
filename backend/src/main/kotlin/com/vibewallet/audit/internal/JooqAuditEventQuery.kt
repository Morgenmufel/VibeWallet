package com.vibewallet.audit.internal

import com.vibewallet.audit.AuditEventEntry
import com.vibewallet.audit.AuditEventFilter
import com.vibewallet.audit.AuditEventPage
import com.vibewallet.audit.AuditEventQuery
import com.vibewallet.audit.InvalidAuditCursorException
import org.jooq.Condition
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.audit.tables.references.AUDIT_EVENT
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID

@Repository
internal class JooqAuditEventQuery(
    private val dslContext: DSLContext,
) : AuditEventQuery {
    @Transactional(readOnly = true)
    override fun query(filter: AuditEventFilter): AuditEventPage {
        require(filter.limit in 1..AuditEventFilter.MAX_LIMIT) {
            "Audit event page limit must be between 1 and ${AuditEventFilter.MAX_LIMIT}"
        }

        val conditions = buildFilterConditions(filter)
        val cursor = filter.cursor?.let(::decodeCursor)
        if (cursor != null) {
            conditions.add(
                AUDIT_EVENT.OCCURRED_AT
                    .lt(cursor.occurredAt)
                    .or(
                        AUDIT_EVENT.OCCURRED_AT
                            .eq(cursor.occurredAt)
                            .and(AUDIT_EVENT.ID.lt(cursor.eventId)),
                    ),
            )
        }

        val records =
            dslContext
                .select(
                    AUDIT_EVENT.ID,
                    AUDIT_EVENT.ACTOR_ID,
                    AUDIT_EVENT.ACTION,
                    AUDIT_EVENT.ENTITY_TYPE,
                    AUDIT_EVENT.ENTITY_REFERENCE,
                    AUDIT_EVENT.REQUEST_ID,
                    AUDIT_EVENT.REASON_CODE,
                    AUDIT_EVENT.CHANGES,
                    AUDIT_EVENT.OCCURRED_AT,
                ).from(AUDIT_EVENT)
                .where(conditions)
                .orderBy(AUDIT_EVENT.OCCURRED_AT.desc(), AUDIT_EVENT.ID.desc())
                .limit(filter.limit + 1)
                .fetch()

        val entries =
            records.take(filter.limit).map { record ->
                AuditEventEntry(
                    id = requireNotNull(record.get(AUDIT_EVENT.ID)),
                    actorId = requireNotNull(record.get(AUDIT_EVENT.ACTOR_ID)),
                    action = requireNotNull(record.get(AUDIT_EVENT.ACTION)),
                    entityType = requireNotNull(record.get(AUDIT_EVENT.ENTITY_TYPE)),
                    entityReference = requireNotNull(record.get(AUDIT_EVENT.ENTITY_REFERENCE)),
                    requestId = record.get(AUDIT_EVENT.REQUEST_ID),
                    reasonCode = record.get(AUDIT_EVENT.REASON_CODE),
                    changes = requireNotNull(record.get(AUDIT_EVENT.CHANGES)).data(),
                    occurredAt = requireNotNull(record.get(AUDIT_EVENT.OCCURRED_AT)),
                )
            }
        val nextCursor =
            if (records.size > filter.limit && entries.isNotEmpty()) {
                encodeCursor(entries.last())
            } else {
                null
            }
        return AuditEventPage(items = entries, nextCursor = nextCursor)
    }

    private fun buildFilterConditions(filter: AuditEventFilter): MutableList<Condition> {
        val conditions = mutableListOf<Condition>()
        filter.action?.let { conditions.add(AUDIT_EVENT.ACTION.eq(it)) }
        filter.entityType?.let { conditions.add(AUDIT_EVENT.ENTITY_TYPE.eq(it)) }
        filter.entityReference?.let { conditions.add(AUDIT_EVENT.ENTITY_REFERENCE.eq(it)) }
        filter.actorId?.let { conditions.add(AUDIT_EVENT.ACTOR_ID.eq(it)) }
        filter.occurredFrom?.let { conditions.add(AUDIT_EVENT.OCCURRED_AT.ge(it)) }
        filter.occurredTo?.let { conditions.add(AUDIT_EVENT.OCCURRED_AT.le(it)) }
        return conditions
    }

    private fun encodeCursor(entry: AuditEventEntry): String {
        val payload = "${entry.occurredAt.toInstant()}|${entry.id}"
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(StandardCharsets.UTF_8))
    }

    private fun decodeCursor(cursor: String): AuditCursor {
        try {
            val decoded = String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8)
            val separatorIndex = decoded.indexOf('|')
            require(separatorIndex > 0)
            val occurredAt =
                OffsetDateTime.ofInstant(
                    Instant.parse(decoded.substring(0, separatorIndex)),
                    ZoneOffset.UTC,
                )
            val eventId = UUID.fromString(decoded.substring(separatorIndex + 1))
            return AuditCursor(occurredAt = occurredAt, eventId = eventId)
        } catch (exception: RuntimeException) {
            throw InvalidAuditCursorException()
        }
    }

    private data class AuditCursor(
        val occurredAt: OffsetDateTime,
        val eventId: UUID,
    )
}
