package com.vibewallet.identity

interface SessionService {
    fun createSession(
        login: String,
        password: String,
        requestId: String?,
    ): LoginSession

    fun authenticate(rawToken: String): AuthenticatedPrincipal?

    fun revokeSession(
        rawToken: String,
        requestId: String?,
    ): Boolean
}
