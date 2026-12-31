package com.vibewallet.api

import com.vibewallet.api.internal.InvalidRequestFieldException
import com.vibewallet.api.internal.RequestIdFilter
import com.vibewallet.audit.AuditEventEntry
import com.vibewallet.audit.AuditEventFilter
import com.vibewallet.audit.AuditEventQuery
import com.vibewallet.audit.AuditEventRecorder
import com.vibewallet.audit.RecordAuditEvent
import com.vibewallet.identity.AuthenticatedPrincipal
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

@RestController
@Tag(name = "Audit", description = "Immutable audit trail queries")
class AuditEventController(
    private val auditEventQuery: AuditEventQuery,
    private val auditEventRecorder: AuditEventRecorder,
    private val jsonMapper: JsonMapper,
) {
    @GetMapping("/api/v1/admin/audit-events")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List audit events with filters and cursor pagination")
    fun listAuditEvents(
        @RequestParam(required = false) action: String?,
        @RequestParam(required = false) entityType: String?,
        @RequestParam(required = false) entityReference: String?,
        @RequestParam(required = false) actorId: String?,
        @RequestParam(required = false) occurredFrom: String?,
        @RequestParam(required = false) occurredTo: String?,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(required = false) limit: Int?,
    ): AuditEventPageResponse {
        val resolvedLimit = limit ?: AuditEventFilter.DEFAULT_LIMIT
        if (resolvedLimit !in 1..AuditEventFilter.MAX_LIMIT) {
            throw InvalidRequestFieldException(
                "limit",
                "limit must be between 1 and ${AuditEventFilter.MAX_LIMIT}",
            )
        }
        val filter =
            AuditEventFilter(
                action = action,
                entityType = entityType,
                entityReference = entityReference,
                actorId = actorId?.let(::parseActorId),
                occurredFrom = occurredFrom?.let { value -> parseOccurredAt("occurredFrom", value) },
                occurredTo = occurredTo?.let { value -> parseOccurredAt("occurredTo", value) },
                cursor = cursor,
                limit = resolvedLimit,
            )
        val page = auditEventQuery.query(filter)
        val principal = SecurityContextHolder.getContext().authentication?.principal as? AuthenticatedPrincipal
        if (principal != null) {
            auditEventRecorder.record(
                RecordAuditEvent(
                    actorId = principal.principalId,
                    action = "audit_events.read",
                    entityType = "audit_event",
                    entityReference = "*",
                    requestId = RequestIdFilter.currentRequestId(),
                ),
            )
        }
        return AuditEventPageResponse(
            items = page.items.map(::toResponse),
            nextCursor = page.nextCursor,
        )
    }

    private fun parseActorId(value: String): UUID =
        try {
            UUID.fromString(value)
        } catch (exception: IllegalArgumentException) {
            throw InvalidRequestFieldException("actorId", "actorId must be a UUID")
        }

    private fun parseOccurredAt(
        fieldName: String,
        value: String,
    ): OffsetDateTime =
        try {
            OffsetDateTime.parse(value)
        } catch (exception: DateTimeParseException) {
            throw InvalidRequestFieldException(fieldName, "$fieldName must be an ISO-8601 timestamp with offset")
        }

    private fun toResponse(entry: AuditEventEntry): AuditEventResponse {
        val changes =
            jsonMapper.readValue(
                entry.changes,
                object : TypeReference<Map<String, Any?>>() {},
            )
        return AuditEventResponse(
            id = entry.id,
            actorId = entry.actorId,
            action = entry.action,
            entityType = entry.entityType,
            entityReference = entry.entityReference,
            requestId = entry.requestId,
            reasonCode = entry.reasonCode,
            changes = changes,
            occurredAt = entry.occurredAt,
        )
    }
}
