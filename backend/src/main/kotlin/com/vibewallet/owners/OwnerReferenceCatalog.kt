package com.vibewallet.owners

import java.util.UUID

/** Lifecycle states of a wallet owner profile. */
enum class WalletOwnerStatus {
    PENDING_KYC,
    ACTIVE,
    REJECTED,
    FROZEN,
}

/** Supported country entry for licensee operations. */
data class SupportedCountry(
    val code: String,
    val name: String,
    val defaultCurrencyCode: String,
    val enabled: Boolean,
)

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
    fun findEnabledCountries(): List<SupportedCountry>

    fun findEnabledOwnerTypes(): List<WalletOwnerType>
}
