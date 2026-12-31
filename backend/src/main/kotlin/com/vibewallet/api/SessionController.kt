package com.vibewallet.api

import com.vibewallet.api.internal.RequestIdFilter
import com.vibewallet.identity.SessionService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Sessions", description = "Login and session lifecycle")
class SessionController(
    private val sessionService: SessionService,
) {
    @PostMapping("/api/v1/sessions")
    @Operation(summary = "Authenticate and create a login session")
    fun createSession(
        @Valid @RequestBody request: CreateSessionRequest,
    ): SessionResponse {
        val session =
            sessionService.createSession(
                login = request.login,
                password = request.password,
                requestId = RequestIdFilter.currentRequestId(),
            )
        return SessionResponse(
            sessionToken = session.token,
            principalId = session.principalId,
            roles = session.roles.map { role -> role.name },
            expiresAt = session.expiresAt,
        )
    }

    @DeleteMapping("/api/v1/sessions/current")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Revoke the current login session")
    fun revokeCurrentSession(): ResponseEntity<Void> {
        val authentication = SecurityContextHolder.getContext().authentication
        val rawToken = authentication?.credentials as? String
        if (rawToken != null) {
            sessionService.revokeSession(rawToken, RequestIdFilter.currentRequestId())
        }
        return ResponseEntity.noContent().build()
    }
}
