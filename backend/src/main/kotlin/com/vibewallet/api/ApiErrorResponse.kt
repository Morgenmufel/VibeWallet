package com.vibewallet.api

import com.fasterxml.jackson.annotation.JsonInclude

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ApiErrorResponse(
    val code: String,
    val message: String,
    val requestId: String,
    val fieldErrors: Map<String, String>? = null,
)
