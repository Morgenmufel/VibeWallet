package com.vibewallet.ledger

import java.util.UUID

/** Purpose classification for wallet and sharded system ledger accounts. */
enum class LedgerAccountPurpose {
    WALLET_AVAILABLE,
    WALLET_RESERVED,
    FX_POSITION,
    FEE_INCOME,
    BANK_CLEARING,
}

/** Accounting stage recorded on a journal transaction. */
enum class JournalTransactionStage {
    RESERVE,
    RELEASE,
    CAPTURE,
    POST,
    RETURN,
}

/** Double-entry posting direction. */
enum class PostingDirection {
    DEBIT,
    CREDIT,
}

/** Single posting entry passed to the database ledger stored procedure. */
data class JournalPostingLine(
    val ledgerAccountId: UUID,
    val currencyCode: String,
    val direction: PostingDirection,
    val amountMinor: Long,
) {
    init {
        require(amountMinor > 0) { "Posting amountMinor must be positive" }
        require(currencyCode.length == 3) { "Currency code must be a 3-letter ISO code" }
    }
}

/** Single transactional boundary for creating ledger accounts and posting append-only journal entries. */
interface LedgerJournalGateway {
    fun createWalletAccount(
        ledgerAccountId: UUID,
        currencyCode: String,
        walletId: UUID,
        purpose: LedgerAccountPurpose,
    ): UUID

    fun createSystemAccount(
        ledgerAccountId: UUID,
        currencyCode: String,
        purpose: LedgerAccountPurpose,
        systemShard: Short,
    ): UUID

    fun recordJournalTransaction(
        journalTransactionId: UUID,
        monetaryOperationId: UUID,
        stage: JournalTransactionStage,
        postings: List<JournalPostingLine>,
    ): UUID
}
