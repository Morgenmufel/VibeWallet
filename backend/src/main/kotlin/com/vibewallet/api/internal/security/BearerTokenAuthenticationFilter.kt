package com.vibewallet.api.internal.security

import com.vibewallet.identity.SessionService
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

internal class BearerTokenAuthenticationFilter(
    private val sessionService: SessionService,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION)
        if (authorizationHeader != null &&
            authorizationHeader.regionMatches(0, BEARER_PREFIX, 0, BEARER_PREFIX.length, ignoreCase = true)
        ) {
            val rawToken = authorizationHeader.substring(BEARER_PREFIX.length).trim()
            if (rawToken.isNotEmpty()) {
                val principal = sessionService.authenticate(rawToken)
                if (principal != null) {
                    val authorities =
                        principal.roles.map { role ->
                            SimpleGrantedAuthority("ROLE_${role.name}")
                        }
                    val authentication =
                        UsernamePasswordAuthenticationToken.authenticated(
                            principal,
                            rawToken,
                            authorities,
                        )
                    SecurityContextHolder.getContext().authentication = authentication
                }
            }
        }
        filterChain.doFilter(request, response)
    }

    companion object {
        private const val BEARER_PREFIX = "Bearer "
    }
}
