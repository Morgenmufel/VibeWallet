package com.vibewallet.owners

/** Lifecycle states of a wallet owner profile. */
enum class WalletOwnerStatus {
    PENDING_KYC,
    ACTIVE,
    REJECTED,
    FROZEN,
}
