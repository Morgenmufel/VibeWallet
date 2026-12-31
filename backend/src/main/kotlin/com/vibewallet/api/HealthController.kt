package com.vibewallet.api

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor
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
        val healthDescriptor = healthEndpoint.health()
        val overallStatus = healthDescriptor.status.code
        val databaseStatus =
            (healthDescriptor as? CompositeHealthDescriptor)
                ?.components
                ?.get("db")
                ?.status
                ?.code
                ?: Status.UNKNOWN.code
        val isHealthy = overallStatus == Status.UP.code && databaseStatus == Status.UP.code
        val effectiveStatus =
            when {
                isHealthy -> Status.UP.code
                overallStatus == Status.UP.code -> Status.DOWN.code
                else -> overallStatus
            }
        val httpStatus = if (isHealthy) HttpStatus.OK else HttpStatus.SERVICE_UNAVAILABLE
        return ResponseEntity.status(httpStatus).body(
            SystemHealthResponse(
                status = effectiveStatus,
                database = databaseStatus,
            ),
        )
    }
}
