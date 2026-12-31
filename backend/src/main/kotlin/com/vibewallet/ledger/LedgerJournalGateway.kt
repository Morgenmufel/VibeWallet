package com.vibewallet.ledger

import java.util.UUID

/** Single transactional boundary for creating ledger accounts and posting append-only journal entries. */
interface LedgerJournalGateway {
    fun createWalletLedgerAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        walletId: UUID,
        purpose: WalletLedgerAccountPurpose,
    ): UUID

    fun createSystemLedgerAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        purpose: SystemLedgerAccountPurpose,
        systemShard: Short,
    ): UUID

    fun recordJournalTransaction(
        journalTransactionId: UUID,
        monetaryOperationId: UUID,
        stage: JournalTransactionStage,
        postings: List<LedgerPosting>,
    ): UUID
}
