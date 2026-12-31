package com.vibewallet.owners

/** Read-only catalog of owner reference configuration stored in the database. */
interface WalletOwnerTypeCatalog {
    fun findEnabledWalletOwnerTypes(): List<WalletOwnerType>
}
