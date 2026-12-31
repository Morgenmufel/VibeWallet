package com.vibewallet.api

import jakarta.validation.constraints.NotBlank

data class CreateSessionRequest(
    @field:NotBlank(message = "login is required")
    val login: String = "",
    @field:NotBlank(message = "password is required")
    val password: String = "",
)
