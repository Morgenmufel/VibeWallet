package com.vibewallet.wallets

/** Read-only catalog of supported wallet currencies. */
interface WalletCurrencyCatalog {
    fun findAllEnabled(): List<WalletCurrency>
}
