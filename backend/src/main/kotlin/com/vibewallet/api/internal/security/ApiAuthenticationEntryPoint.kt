package com.vibewallet.api.internal.security

import com.vibewallet.api.ApiErrorResponse
import com.vibewallet.api.internal.RequestIdFilter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import tools.jackson.databind.json.JsonMapper
import java.nio.charset.StandardCharsets

internal class ApiAuthenticationEntryPoint(
    private val jsonMapper: JsonMapper,
) : AuthenticationEntryPoint {
    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        writeError(
            response = response,
            status = HttpStatus.UNAUTHORIZED,
            code = "AUTHENTICATION_REQUIRED",
            message = "Authentication is required",
        )
    }

    private fun writeError(
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
        message: String,
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = StandardCharsets.UTF_8.name()
        jsonMapper.writeValue(
            response.outputStream,
            ApiErrorResponse(
                code = code,
                message = message,
                requestId = RequestIdFilter.currentRequestId(),
            ),
        )
    }
}
