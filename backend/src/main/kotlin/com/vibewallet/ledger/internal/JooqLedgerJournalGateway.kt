package com.vibewallet.ledger.internal

import com.vibewallet.ledger.CurrencyCode
import com.vibewallet.ledger.JournalPostingLine
import com.vibewallet.ledger.JournalTransactionStage
import com.vibewallet.ledger.LedgerJournalGateway
import com.vibewallet.ledger.SystemLedgerAccountPurpose
import com.vibewallet.ledger.WalletLedgerAccountPurpose
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.ledger.routines.references.createLedgerAccount
import vibewallet.jooq.ledger.routines.references.recordJournalTransaction
import java.util.UUID

@Repository
internal class JooqLedgerJournalGateway(
    private val dslContext: DSLContext,
) : LedgerJournalGateway {
    @Transactional
    override fun createWalletAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        walletId: UUID,
        purpose: WalletLedgerAccountPurpose,
    ): UUID =
        requireNotNull(
            createLedgerAccount(
                configuration = dslContext.configuration(),
                pLedgerAccountId = ledgerAccountId,
                pCurrencyCode = currencyCode.value,
                pWalletId = walletId,
                pPurpose = purpose.name,
                pSystemShard = null,
            ),
        )

    @Transactional
    override fun createSystemAccount(
        ledgerAccountId: UUID,
        currencyCode: CurrencyCode,
        purpose: SystemLedgerAccountPurpose,
        systemShard: Short,
    ): UUID {
        require(systemShard >= 0) { "systemShard must be non-negative: $systemShard" }
        return requireNotNull(
            createLedgerAccount(
                configuration = dslContext.configuration(),
                pLedgerAccountId = ledgerAccountId,
                pCurrencyCode = currencyCode.value,
                pWalletId = null,
                pPurpose = purpose.name,
                pSystemShard = systemShard,
            ),
        )
    }

    @Transactional
    override fun recordJournalTransaction(
        journalTransactionId: UUID,
        monetaryOperationId: UUID,
        stage: JournalTransactionStage,
        postings: List<JournalPostingLine>,
    ): UUID {
        require(postings.size >= 2) { "Journal transaction requires at least two posting lines" }

        val accountIds = postings.map { it.ledgerAccountId }.toTypedArray<UUID?>()
        val currencyCodes = postings.map { it.currencyCode.value }.toTypedArray<String?>()
        val directions = postings.map { it.postingDirection.name }.toTypedArray<String?>()
        val amounts = postings.map { it.postingAmountMinor }.toTypedArray<Long?>()

        return requireNotNull(
            recordJournalTransaction(
                configuration = dslContext.configuration(),
                pJournalTransactionId = journalTransactionId,
                pMonetaryOperationId = monetaryOperationId,
                pStage = stage.name,
                pLedgerAccountIds = accountIds,
                pCurrencyCodes = currencyCodes,
                pPostingDirections = directions,
                pPostingAmountsMinor = amounts,
            ),
        )
    }
}
