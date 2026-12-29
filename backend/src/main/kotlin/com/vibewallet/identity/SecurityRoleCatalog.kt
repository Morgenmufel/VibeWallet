package com.vibewallet.identity

/** Roles supported across the VibeWallet security boundary. */
enum class SecurityRoleCode {
    OWNER,
    KYC_OPERATOR,
    PAYMENT_OPERATOR,
    ADMIN,
    INTEGRATION,
    DEMO_OPERATOR,
}

/** Reference catalog entry describing an application security role. */
data class SecurityRole(
    val code: SecurityRoleCode,
    val label: String,
    val description: String,
)

/** Read-only catalog of configured security roles. */
interface SecurityRoleCatalog {
    fun findAll(): List<SecurityRole>
}
