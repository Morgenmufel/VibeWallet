package com.vibewallet.owners

import java.util.UUID

/** Configured category of wallet owners. */
data class WalletOwnerType(
    val id: UUID,
    val code: String,
    val label: String,
    val personalRegistrationEnabled: Boolean,
    val enabled: Boolean,
)
