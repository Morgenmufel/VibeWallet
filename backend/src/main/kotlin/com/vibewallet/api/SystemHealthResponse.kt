package com.vibewallet.api

import io.swagger.v3.oas.annotations.media.Schema

/** Public service health summary returned by GET /health. */
@Schema(description = "Service liveness and database connectivity status")
data class SystemHealthResponse(
    val status: String,
    val database: String,
)
