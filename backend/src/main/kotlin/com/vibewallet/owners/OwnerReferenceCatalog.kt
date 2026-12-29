package com.vibewallet.owners

import java.util.UUID

/** Lifecycle states of a wallet owner profile. */
enum class WalletOwnerStatus {
    PENDING_KYC,
    ACTIVE,
    REJECTED,
    FROZEN,
}

/** Configured category of wallet owners. */
data class WalletOwnerType(
    val id: UUID,
    val code: String,
    val label: String,
    val personalRegistrationEnabled: Boolean,
    val enabled: Boolean,
)

/** Read-only catalog of owner reference configuration stored in the database. */
interface OwnerReferenceCatalog {
    fun findEnabledOwnerTypes(): List<WalletOwnerType>
}
