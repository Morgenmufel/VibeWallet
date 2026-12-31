package com.vibewallet.ledger.internal

import com.vibewallet.ledger.CurrencyCode
import com.vibewallet.ledger.JournalTransactionStage
import com.vibewallet.ledger.LedgerJournalGateway
import com.vibewallet.ledger.LedgerPosting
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
    override fun createWalletLedgerAccount(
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
    override fun createSystemLedgerAccount(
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
        postings: List<LedgerPosting>,
    ): UUID {
        require(postings.size >= 2) { "Journal transaction requires at least two posting lines" }

        val ledgerAccountIds = arrayOfNulls<UUID>(postings.size)
        val currencyCodes = arrayOfNulls<String>(postings.size)
        val postingDirections = arrayOfNulls<String>(postings.size)
        val postingAmountsMinor = arrayOfNulls<Long>(postings.size)
        postings.forEachIndexed { index, posting ->
            ledgerAccountIds[index] = posting.ledgerAccountId
            currencyCodes[index] = posting.currencyCode.value
            postingDirections[index] = posting.postingDirection.name
            postingAmountsMinor[index] = posting.postingAmountMinor
        }

        return requireNotNull(
            recordJournalTransaction(
                configuration = dslContext.configuration(),
                pJournalTransactionId = journalTransactionId,
                pMonetaryOperationId = monetaryOperationId,
                pStage = stage.name,
                pLedgerAccountIds = ledgerAccountIds,
                pCurrencyCodes = currencyCodes,
                pPostingDirections = postingDirections,
                pPostingAmountsMinor = postingAmountsMinor,
            ),
        )
    }
}
