package com.vibewallet.ledger

import com.vibewallet.ledger.internal.JooqLedgerJournalGateway
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.util.UUID

class LedgerValueTypesTest {
    @ParameterizedTest
    @ValueSource(strings = ["USD", "EUR", "JPY", "KWD"])
    fun `accepts valid uppercase ISO currency codes`(code: String) {
        assertThat(CurrencyCode(code).value).isEqualTo(code)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "US", "USDD", "rub", "123", "   ", "RU1"])
    fun `rejects invalid currency codes`(code: String) {
        assertThatThrownBy { CurrencyCode(code) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `rejects non-positive posting amount`() {
        assertThatThrownBy {
            JournalPostingLine(
                ledgerAccountId = UUID.randomUUID(),
                currencyCode = CurrencyCode("RUB"),
                postingDirection = PostingDirection.DEBIT,
                postingAmountMinor = 0L,
            )
        }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `gateway rejects negative system shard before touching database`() {
        val dslContext = mock(DSLContext::class.java)
        val gateway = JooqLedgerJournalGateway(dslContext)

        assertThatThrownBy {
            gateway.createSystemAccount(
                ledgerAccountId = UUID.randomUUID(),
                currencyCode = CurrencyCode("RUB"),
                purpose = SystemLedgerAccountPurpose.BANK_CLEARING,
                systemShard = -1,
            )
        }.isInstanceOf(IllegalArgumentException::class.java)

        verifyNoInteractions(dslContext)
    }

    @Test
    fun `gateway rejects fewer than two postings before touching database`() {
        val dslContext = mock(DSLContext::class.java)
        val gateway = JooqLedgerJournalGateway(dslContext)
        val singleLine =
            listOf(
                JournalPostingLine(
                    ledgerAccountId = UUID.randomUUID(),
                    currencyCode = CurrencyCode("RUB"),
                    postingDirection = PostingDirection.DEBIT,
                    postingAmountMinor = 100L,
                ),
            )

        assertThatThrownBy {
            gateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = UUID.randomUUID(),
                stage = JournalTransactionStage.POST,
                postings = emptyList(),
            )
        }.isInstanceOf(IllegalArgumentException::class.java)

        assertThatThrownBy {
            gateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = UUID.randomUUID(),
                stage = JournalTransactionStage.POST,
                postings = singleLine,
            )
        }.isInstanceOf(IllegalArgumentException::class.java)

        verifyNoInteractions(dslContext)
    }
}
