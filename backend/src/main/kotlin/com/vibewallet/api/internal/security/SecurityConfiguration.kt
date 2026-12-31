package com.vibewallet.api.internal.security

import com.vibewallet.identity.SecurityRoleCode
import com.vibewallet.identity.SessionService
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import tools.jackson.databind.json.JsonMapper

@Configuration
internal class SecurityConfiguration(
    private val sessionService: SessionService,
    private val jsonMapper: JsonMapper,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val authenticationEntryPoint = ApiAuthenticationEntryPoint(jsonMapper)
        val accessDeniedHandler = ApiAccessDeniedHandler(jsonMapper)
        return http
            .csrf { configurer -> configurer.disable() }
            .httpBasic { configurer -> configurer.disable() }
            .formLogin { configurer -> configurer.disable() }
            .logout { configurer -> configurer.disable() }
            .sessionManagement { configurer ->
                configurer.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }.exceptionHandling { configurer ->
                configurer
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler)
            }.authorizeHttpRequests { requests ->
                requests
                    .requestMatchers(HttpMethod.POST, "/api/v1/sessions")
                    .permitAll()
                    .requestMatchers(
                        "/health",
                        "/error",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/v3/api-docs",
                        "/v3/api-docs/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                    ).permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/admin/audit-events")
                    .hasRole(SecurityRoleCode.ADMIN.name)
                    .anyRequest()
                    .authenticated()
            }.addFilterBefore(
                BearerTokenAuthenticationFilter(sessionService),
                UsernamePasswordAuthenticationFilter::class.java,
            ).build()
    }
}
