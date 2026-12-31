package com.vibewallet.api.internal

import com.vibewallet.api.ApiErrorResponse
import com.vibewallet.audit.InvalidAuditCursorException
import com.vibewallet.identity.IntegrationActionDeniedException
import com.vibewallet.identity.InvalidCredentialsException
import com.vibewallet.identity.WalletOwnerIdRequiredException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.validation.FieldError
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.NoHandlerFoundException
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
internal class ApiExceptionHandler {
    private val logger = LoggerFactory.getLogger(ApiExceptionHandler::class.java)

    @ExceptionHandler(InvalidCredentialsException::class)
    fun handleInvalidCredentials(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.UNAUTHORIZED,
            code = "INVALID_CREDENTIALS",
            message = "Invalid login or password",
        )

    @ExceptionHandler(AuthenticationException::class)
    fun handleAuthenticationException(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.UNAUTHORIZED,
            code = "AUTHENTICATION_REQUIRED",
            message = "Authentication is required",
        )

    @ExceptionHandler(AccessDeniedException::class, IntegrationActionDeniedException::class)
    fun handleAccessDenied(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.FORBIDDEN,
            code = "ACCESS_DENIED",
            message = "Access is denied",
        )

    @ExceptionHandler(WalletOwnerIdRequiredException::class)
    fun handleWalletOwnerIdRequired(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = mapOf("walletOwnerId" to "walletOwnerId is required for integration actions"),
        )

    @ExceptionHandler(InvalidAuditCursorException::class)
    fun handleInvalidAuditCursor(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = mapOf("cursor" to "cursor is invalid"),
        )

    @ExceptionHandler(InvalidRequestFieldException::class)
    fun handleInvalidRequestField(exception: InvalidRequestFieldException): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = mapOf(exception.fieldName to exception.message),
        )

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationException(exception: MethodArgumentNotValidException): ResponseEntity<ApiErrorResponse> {
        val fieldErrors =
            exception.bindingResult.fieldErrors.associate { fieldError ->
                fieldError.toFieldErrorEntry()
            }
        return errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = fieldErrors,
        )
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadableMessage(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request body is missing or malformed",
        )

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun handleMissingParameter(exception: MissingServletRequestParameterException): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = mapOf(exception.parameterName to "parameter is required"),
        )

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleTypeMismatch(exception: MethodArgumentTypeMismatchException): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.BAD_REQUEST,
            code = "INVALID_REQUEST",
            message = "Request validation failed",
            fieldErrors = mapOf(exception.name to "invalid value"),
        )

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun handleUnsupportedMediaType(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            code = "UNSUPPORTED_MEDIA_TYPE",
            message = "Media type is not supported",
        )

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotSupported(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.METHOD_NOT_ALLOWED,
            code = "INVALID_REQUEST",
            message = "Request method is not supported",
        )

    @ExceptionHandler(NoResourceFoundException::class, NoHandlerFoundException::class)
    fun handleNotFound(): ResponseEntity<ApiErrorResponse> =
        errorResponse(
            status = HttpStatus.NOT_FOUND,
            code = "RESOURCE_NOT_FOUND",
            message = "Resource not found",
        )

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(exception: Exception): ResponseEntity<ApiErrorResponse> {
        val requestId = RequestIdFilter.currentRequestId()
        logger.error("Unhandled API error for request {}", requestId, exception)
        return ApiErrorResponse(
            code = "INTERNAL_ERROR",
            message = "An unexpected error occurred",
            requestId = requestId,
        ).let { body -> ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body) }
    }

    private fun FieldError.toFieldErrorEntry(): Pair<String, String> =
        (field.ifBlank { "request" }) to (defaultMessage ?: "invalid value")

    private fun errorResponse(
        status: HttpStatus,
        code: String,
        message: String,
        fieldErrors: Map<String, String>? = null,
    ): ResponseEntity<ApiErrorResponse> =
        ResponseEntity
            .status(status)
            .body(
                ApiErrorResponse(
                    code = code,
                    message = message,
                    requestId = RequestIdFilter.currentRequestId(),
                    fieldErrors = fieldErrors,
                ),
            )
}
