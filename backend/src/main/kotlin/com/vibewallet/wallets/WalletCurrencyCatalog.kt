package com.vibewallet.wallets

/** Supported currency definition with minor unit decimal scale. */
data class WalletCurrency(
    val code: String,
    val name: String,
    val minorUnitScale: Int,
    val enabled: Boolean,
)

/** Read-only catalog of supported wallet currencies. */
interface WalletCurrencyCatalog {
    fun findAllEnabled(): List<WalletCurrency>
}
