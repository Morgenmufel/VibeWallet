package com.vibewallet.ledger.internal

import com.vibewallet.ledger.JournalPostingLine
import com.vibewallet.ledger.JournalTransactionStage
import com.vibewallet.ledger.LedgerAccountPurpose
import com.vibewallet.ledger.LedgerJournalGateway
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
        currencyCode: String,
        walletId: UUID,
        purpose: LedgerAccountPurpose,
    ): UUID {
        require(
            purpose == LedgerAccountPurpose.WALLET_AVAILABLE ||
                purpose == LedgerAccountPurpose.WALLET_RESERVED,
        ) {
            "Wallet ledger account purpose must be WALLET_AVAILABLE or WALLET_RESERVED"
        }
        return requireNotNull(
            createLedgerAccount(
                configuration = dslContext.configuration(),
                pLedgerAccountId = ledgerAccountId,
                pCurrencyCode = currencyCode,
                pWalletId = walletId,
                pPurpose = purpose.name,
                pSystemShard = null,
            ),
        )
    }

    @Transactional
    override fun createSystemAccount(
        ledgerAccountId: UUID,
        currencyCode: String,
        purpose: LedgerAccountPurpose,
        systemShard: Short,
    ): UUID {
        require(
            purpose != LedgerAccountPurpose.WALLET_AVAILABLE &&
                purpose != LedgerAccountPurpose.WALLET_RESERVED,
        ) {
            "System ledger account purpose cannot be WALLET_AVAILABLE or WALLET_RESERVED"
        }
        return requireNotNull(
            createLedgerAccount(
                configuration = dslContext.configuration(),
                pLedgerAccountId = ledgerAccountId,
                pCurrencyCode = currencyCode,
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
        val currencyCodes = postings.map { it.currencyCode }.toTypedArray<String?>()
        val directions = postings.map { it.direction.name }.toTypedArray<String?>()
        val amounts = postings.map { it.amountMinor }.toTypedArray<Long?>()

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
