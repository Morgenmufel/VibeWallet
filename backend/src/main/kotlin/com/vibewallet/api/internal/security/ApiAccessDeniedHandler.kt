package com.vibewallet.api.internal.security

import com.vibewallet.api.ApiErrorResponse
import com.vibewallet.api.internal.RequestIdFilter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.web.access.AccessDeniedHandler
import tools.jackson.databind.json.JsonMapper
import java.nio.charset.StandardCharsets

internal class ApiAccessDeniedHandler(
    private val jsonMapper: JsonMapper,
) : AccessDeniedHandler {
    override fun handle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        accessDeniedException: AccessDeniedException,
    ) {
        response.status = HttpStatus.FORBIDDEN.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = StandardCharsets.UTF_8.name()
        jsonMapper.writeValue(
            response.outputStream,
            ApiErrorResponse(
                code = "ACCESS_DENIED",
                message = "Access is denied",
                requestId = RequestIdFilter.currentRequestId(),
            ),
        )
    }
}
