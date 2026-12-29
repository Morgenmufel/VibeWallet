package com.vibewallet.api

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint
import org.springframework.boot.health.contributor.Status
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Infrastructure health check endpoint exposed for runtime and container readiness probes. */
@RestController
@Tag(name = "Health", description = "Service health and database readiness checks")
class HealthController(
    private val healthEndpoint: HealthEndpoint,
) {
    @GetMapping("/health")
    @Operation(summary = "Check application and PostgreSQL health")
    fun checkHealth(): ResponseEntity<SystemHealthResponse> {
        val overallStatus = healthEndpoint.health().status.code
        val databaseStatus = healthEndpoint.healthForPath("db")?.status?.code ?: Status.UNKNOWN.code
        val httpStatus =
            if (overallStatus == Status.UP.code) {
                HttpStatus.OK
            } else {
                HttpStatus.SERVICE_UNAVAILABLE
            }
        return ResponseEntity.status(httpStatus).body(
            SystemHealthResponse(
                status = overallStatus,
                database = databaseStatus,
            ),
        )
    }
}
