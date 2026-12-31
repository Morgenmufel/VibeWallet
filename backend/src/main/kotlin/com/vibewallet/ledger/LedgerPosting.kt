package com.vibewallet.ledger

import java.util.UUID

/** Single posting entry passed to the database ledger stored procedure. */
data class LedgerPosting(
    val ledgerAccountId: UUID,
    val currencyCode: CurrencyCode,
    val postingDirection: PostingDirection,
    val postingAmountMinor: Long,
) {
    init {
        require(postingAmountMinor > 0) { "postingAmountMinor must be positive" }
    }
}
