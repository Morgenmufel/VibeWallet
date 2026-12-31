package com.vibewallet.identity

/** Reference catalog entry describing an application security role. */
data class SecurityRole(
    val code: SecurityRoleCode,
    val label: String,
    val description: String,
)
