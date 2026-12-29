package com.vibewallet.ledger

import java.util.UUID

private val ISO_CURRENCY_CODE_REGEX = Regex("^[A-Z]{3}$")

/** Three-letter uppercase ISO currency code matching the SQL constraint `^[A-Z]{3}$`. */
@JvmInline
value class CurrencyCode(
    val value: String,
) {
    init {
        require(ISO_CURRENCY_CODE_REGEX.matches(value)) {
            "Currency code must match ^[A-Z]{3}$: '$value'"
        }
    }
}

/** Purpose classification for wallet-owned ledger accounts. */
enum class WalletLedgerAccountPurpose {
    WALLET_AVAILABLE,
    WALLET_RESERVED,
}

/** Purpose classification for sharded licensee system ledger accounts. */
enum class SystemLedgerAccountPurpose {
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
    val currencyCode: CurrencyCode,
    val postingDirection: PostingDirection,
    val postingAmountMinor: Long,
) {
    init {
        require(postingAmountMinor > 0) { "postingAmountMinor must be positive" }
    }
}

/** Single transactional boundary for creating ledger accounts and posting append-only journal entries. */
interface LedgerJournalGateway {
    fun createWalletAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        walletId: UUID,
        purpose: WalletLedgerAccountPurpose,
    ): UUID

    fun createSystemAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        purpose: SystemLedgerAccountPurpose,
        systemShard: Short,
    ): UUID

    fun recordJournalTransaction(
        journalTransactionId: UUID,
        monetaryOperationId: UUID,
        stage: JournalTransactionStage,
        postings: List<JournalPostingLine>,
    ): UUID
}
